package com.example.bookstore.Controller;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.Categories;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Service.BooksService;
import com.example.bookstore.Service.CategoriesService;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Service.OrdersService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/ai")
public class AiChatController {

    private static final String SESSION_HISTORY_KEY = "aiChatHistory";
    private static final int MAX_HISTORY_TURNS = 8;
    private static final Pattern DIACRITICS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");

    @Value("${gemini.api.key:}")
    private String geminiApiKey;

    @Value("${gemini.model:gemini-2.5-flash}")
    private String geminiModel;

    @Autowired
    private BooksService booksService;

    @Autowired
    private CategoriesService categoriesService;

    @Autowired
    private OrdersService ordersService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public record ChatRequest(String message) {}
    public record ChatReply(String reply, String mode) {}
    public record ChatTurn(String role, String text) {}
    public record ResetReply(boolean ok) {}

    @PostMapping("/chat")
    @Transactional(readOnly = true)
    public ResponseEntity<ChatReply> chat(@RequestBody ChatRequest request, HttpSession session) {
        String userMessage = request != null && request.message() != null ? request.message().trim() : "";
        if (userMessage.isEmpty()) {
            return ResponseEntity.badRequest().body(new ChatReply("Bạn hãy nhập câu hỏi để mình hỗ trợ nhé!", "local"));
        }
        if (userMessage.length() > 1000) {
            return ResponseEntity.badRequest().body(new ChatReply("Tin nhắn tối đa 1.000 ký tự bạn nhé.", "local"));
        }

        List<Books> allBooks = booksService.searchAndFilter(null, null);
        List<Categories> allCategories = categoriesService.getAllCategories();

        User currentUser = (User) session.getAttribute("currentUser");
        CultivationHelper.RealmInfo realm = resolveRealm(currentUser);

        List<ChatTurn> history = getHistory(session);
        String reply;
        String mode;

        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            String aiText = callGemini(userMessage, allBooks, allCategories, currentUser, realm, history);
            if (aiText != null && !aiText.isBlank()) {
                reply = aiText;
                mode = "gemini";
            } else {
                reply = buildLocalFallbackReply(userMessage, allBooks, allCategories, currentUser, realm);
                mode = "local";
            }
        } else {
            reply = buildLocalFallbackReply(userMessage, allBooks, allCategories, currentUser, realm);
            mode = "local";
        }

        history.add(new ChatTurn("user", userMessage));
        history.add(new ChatTurn("model", reply));
        while (history.size() > MAX_HISTORY_TURNS * 2) {
            history.remove(0);
        }

        return ResponseEntity.ok(new ChatReply(reply, mode));
    }

    @PostMapping("/reset")
    public ResponseEntity<ResetReply> reset(HttpSession session) {
        session.removeAttribute(SESSION_HISTORY_KEY);
        return ResponseEntity.ok(new ResetReply(true));
    }

    @SuppressWarnings("unchecked")
    private List<ChatTurn> getHistory(HttpSession session) {
        List<ChatTurn> history = (List<ChatTurn>) session.getAttribute(SESSION_HISTORY_KEY);
        if (history == null) {
            history = new ArrayList<>();
            session.setAttribute(SESSION_HISTORY_KEY, history);
        }
        return history;
    }

    private CultivationHelper.RealmInfo resolveRealm(User currentUser) {
        if (currentUser == null) {
            return CultivationHelper.calculateRealm(0, 0, null);
        }
        User fresh = userRepository.findById(currentUser.getId()).orElse(currentUser);
        return CultivationHelper.calculateForUser(fresh, ordersService.getOrdersByUserId(fresh.getId()));
    }

    private String callGemini(String userMessage,
                              List<Books> allBooks,
                              List<Categories> allCategories,
                              User currentUser,
                              CultivationHelper.RealmInfo realm,
                              List<ChatTurn> history) {
        try {
            String systemPrompt = buildSystemPrompt(allBooks, allCategories, currentUser, realm);

            List<Object> contents = new ArrayList<>();
            for (ChatTurn turn : history) {
                contents.add(Map.of(
                        "role", turn.role(),
                        "parts", List.of(Map.of("text", turn.text()))
                ));
            }
            contents.add(Map.of(
                    "role", "user",
                    "parts", List.of(Map.of("text", userMessage))
            ));

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("system_instruction", Map.of("parts", List.of(Map.of("text", systemPrompt))));
            body.put("contents", contents);
            body.put("generationConfig", Map.of(
                    "temperature", 0.6,
                    "maxOutputTokens", 500
            ));

            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + geminiModel + ":generateContent?key=" + geminiApiKey.trim();

            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return null;
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            return textNode.isMissingNode() ? null : textNode.asText().trim();
        } catch (Exception e) {
            return null;
        }
    }

    private String buildSystemPrompt(List<Books> allBooks,
                                     List<Categories> allCategories,
                                     User currentUser,
                                     CultivationHelper.RealmInfo realm) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là Trợ lý AI tư vấn sách của nhà sách trực tuyến Tàng Kinh Các - BookStore.\n");
        sb.append("Quy tắc trả lời:\n");
        sb.append("- Trả lời tiếng Việt ngắn gọn, thân thiện, tự nhiên.\n");
        sb.append("- CHỈ gợi ý những cuốn sách có trong danh sách kho bên dưới, không tự bịa sách ngoài kho.\n");
        sb.append("- Khi nhắc tới một cuốn sách trong kho, luôn gắn link theo đúng định dạng Markdown: [Tên sách](/shop/book/ID).\n");
        sb.append("- Nếu khách có ưu đãi Cảnh giới > 0%, hãy nhắc luôn giá sau giảm cho khách.\n\n");

        if (currentUser != null) {
            sb.append("Thông tin khách hàng hiện tại: ").append(currentUser.getFullName())
                    .append(" | Cảnh giới: ").append(realm.name)
                    .append(" | Giảm giá tự động: ").append(realm.discountPercent).append("%")
                    .append(" | Tiến độ: ").append(realm.nextGoalText).append("\n\n");
        } else {
            sb.append("Khách hàng hiện chưa đăng nhập (có thể nhắc khách đăng nhập để tích điểm Cảnh giới giảm tới 25%).\n\n");
        }

        sb.append("Các thể loại hiện có: ");
        for (int i = 0; i < allCategories.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(allCategories.get(i).getName());
        }
        sb.append("\n\nDanh sách sách hiện có trong kho (tối đa 40 cuốn):\n");

        allBooks.stream().limit(40).forEach(b -> {
            String cat = b.getCategories() != null ? b.getCategories().getName() : "Khác";
            String desc = b.getDescription() != null ? b.getDescription().replaceAll("\\s+", " ").trim() : "";
            if (desc.length() > 90) desc = desc.substring(0, 90) + "...";
            sb.append("- ID=").append(b.getId())
                    .append(" | Tên: ").append(b.getTitle())
                    .append(" | Tác giả: ").append(b.getAuthor() != null ? b.getAuthor() : "Chưa rõ")
                    .append(" | Thể loại: ").append(cat)
                    .append(" | Giá gốc: ").append(formatMoney(b.getPrice()))
                    .append(" | Tồn kho: ").append(b.getQuantity())
                    .append(" | Mô tả: ").append(desc)
                    .append("\n");
        });

        return sb.toString();
    }

    private String buildLocalFallbackReply(String rawMessage,
                                           List<Books> allBooks,
                                           List<Categories> allCategories,
                                           User currentUser,
                                           CultivationHelper.RealmInfo realm) {
        String q = normalize(rawMessage);

        // 1. Hỏi về cảnh giới / ưu đãi / giảm giá
        if (q.contains("canh gioi") || q.contains("uu dai") || q.contains("giam gia") || q.contains("vip") || q.contains("khuyen mai")) {
            if (currentUser == null) {
                return "Bạn chưa đăng nhập nên hiện đang ở mức khách. Hãy [Đăng nhập](/login) hoặc [Đăng ký](/register) để mua sách tích điểm nâng **Cảnh giới** và nhận giảm giá tự động từ **2% đến 25%** cho mọi đơn hàng nhé!";
            }
            return "Chào **" + currentUser.getFullName() + "**! Hiện tại bạn đang ở cảnh giới **" + realm.name
                    + "** (ưu đãi tự động **-" + realm.discountPercent + "%** mọi đơn hàng).\n"
                    + "• Quyền lợi: " + realm.perks + "\n"
                    + "• Mục tiêu tiếp theo: " + realm.nextGoalText + "\n"
                    + "Xem chi tiết tại [Tài khoản & Cảnh giới](/account).";
        }

        // 2. Lọc sách dưới 100k / giá rẻ
        if (q.contains("duoi 100") || q.contains("gia re") || q.contains("re nhat")) {
            List<Books> cheap = allBooks.stream()
                    .filter(b -> b.getQuantity() > 0 && b.getPrice() <= 100000)
                    .sorted(Comparator.comparingDouble(Books::getPrice))
                    .limit(5)
                    .toList();
            if (cheap.isEmpty()) {
                cheap = allBooks.stream()
                        .filter(b -> b.getQuantity() > 0)
                        .sorted(Comparator.comparingDouble(Books::getPrice))
                        .limit(5)
                        .toList();
            }
            return formatBookList("Dưới đây là các đầu sách giá tốt đang còn hàng:", cheap, realm);
        }

        // 3. Tìm sách khớp từ khóa tên sách / tác giả / thể loại
        String[] tokens = q.split("\\s+");
        List<Books> matched = allBooks.stream()
                .filter(b -> {
                    String hay = normalize(
                            (b.getTitle() != null ? b.getTitle() : "") + " "
                                    + (b.getAuthor() != null ? b.getAuthor() : "") + " "
                                    + (b.getCategories() != null ? b.getCategories().getName() : "") + " "
                                    + (b.getDescription() != null ? b.getDescription() : "")
                    );
                    for (String t : tokens) {
                        if (t.length() >= 2 && !isStopWord(t) && hay.contains(t)) {
                            return true;
                        }
                    }
                    return false;
                })
                .limit(5)
                .toList();

        if (!matched.isEmpty()) {
            return formatBookList("Mình tìm thấy các cuốn sách phù hợp trong kho Tàng Kinh Các:", matched, realm);
        }

        // 4. Hỏi thể loại
        if (q.contains("the loai") || q.contains("danh muc")) {
            String cats = allCategories.stream().map(Categories::getName).reduce((a, b) -> a + ", " + b).orElse("Đang cập nhật");
            return "Hiện BookStore có các thể loại: **" + cats + "**.\nBạn muốn mình gợi ý sách thuộc thể loại nào?";
        }

        // 5. Gợi ý mặc định
        List<Books> picks = allBooks.stream().filter(b -> b.getQuantity() > 0).limit(4).toList();
        return formatBookList("Mình có thể gợi ý nhanh vài đầu sách nổi bật hiện có tại BookStore:", picks, realm)
                + "\nBạn có thể hỏi mình theo **tên sách**, **tác giả**, **thể loại**, **sách dưới 100k** hoặc **ưu đãi Cảnh giới** nhé!";
    }

    private String formatBookList(String intro, List<Books> books, CultivationHelper.RealmInfo realm) {
        if (books.isEmpty()) {
            return "Hiện kho chưa có đầu sách phù hợp. Bạn thử xem toàn bộ [Kho sách](/shop) nhé!";
        }
        StringBuilder sb = new StringBuilder(intro).append("\n");
        for (Books b : books) {
            double finalPrice = realm.discountPercent > 0
                    ? Math.round(b.getPrice() * (100 - realm.discountPercent) / 100.0)
                    : b.getPrice();
            sb.append("• [").append(b.getTitle()).append("](/shop/book/").append(b.getId()).append(")")
                    .append(" — **").append(formatMoney(finalPrice)).append("**");
            if (realm.discountPercent > 0) {
                sb.append(" (giảm ").append(realm.discountPercent).append("%)");
            }
            sb.append(b.getQuantity() > 0 ? " • Còn hàng" : " • Hết hàng").append("\n");
        }
        return sb.toString().trim();
    }

    private String formatMoney(double amount) {
        NumberFormat nf = NumberFormat.getInstance(new Locale("vi", "VN"));
        return nf.format(Math.round(amount)) + " đ";
    }

    private String normalize(String input) {
        if (input == null) return "";
        String nfd = Normalizer.normalize(input, Normalizer.Form.NFD);
        return DIACRITICS.matcher(nfd).replaceAll("").replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }

    private boolean isStopWord(String word) {
        return Set.of("sach", "cuon", "cho", "minh", "anh", "em", "toi", "tim", "mua", "co", "khong", "nao", "hay", "goi", "voi", "ve", "la", "gi", "cua", "ban").contains(word);
    }
}