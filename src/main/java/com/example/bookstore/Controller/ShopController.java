package com.example.bookstore.Controller;

import jakarta.validation.Valid;
import org.springframework.validation.BindingResult;
import com.example.bookstore.Request.FormRules;
import com.example.bookstore.Request.CustomerForms;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Entity.ViewHistory;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Repository.ViewHistoryRepository;
import com.example.bookstore.Response.CartItem;
import com.example.bookstore.Service.BooksService;
import com.example.bookstore.Service.CategoriesService;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Service.OrdersService;
import com.example.bookstore.Service.OrderRejectedException;
import org.springframework.web.util.WebUtils;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.example.bookstore.Entity.OrderDetails;
import com.example.bookstore.Repository.OrdersRepository;

import com.example.bookstore.Entity.ForumPost;
import com.example.bookstore.Repository.ForumPostRepository;
import java.time.format.DateTimeFormatter;

import java.time.LocalDateTime;
import java.util.*;

@Controller
@RequestMapping("/shop")
public class ShopController {

    @Autowired
    private BooksService booksService;

    @Autowired
    private CategoriesService categoriesService;

    @Autowired
    private OrdersService ordersService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ViewHistoryRepository viewHistoryRepository;

    @Autowired(required = false)
    private OrdersRepository ordersRepository;

    @Autowired(required = false)
    private ForumPostRepository forumPostRepository;

    @SuppressWarnings("unchecked")
    private Map<Integer, Integer> getCartFromSession(HttpSession session) {
        Map<Integer, Integer> cart = (Map<Integer, Integer>) session.getAttribute("cart");
        if (cart == null) {
            cart = new HashMap<>();
            session.setAttribute("cart", cart);
        }
        return cart;
    }

    private long getCartItemCount(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            return getCartFromSession(session).values().stream().mapToLong(Integer::longValue).sum();
        }
    }

    private List<CartItem> cartItems(Map<Integer, Integer> cart) {
        List<CartItem> items = new ArrayList<>();
        for (var entry : cart.entrySet()) {
            items.add(new CartItem(entry.getKey(), booksService.getById(entry.getKey()), entry.getValue()));
        }
        return items;
    }

    private boolean canCheckout(List<CartItem> items) {
        return !items.isEmpty() && items.stream().allMatch(CartItem::isAvailable);
    }

    private CultivationHelper.RealmInfo resolveCurrentRealm(HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return CultivationHelper.calculateRealm(0, 0, null);
        }
        User freshUser = userRepository.findById(currentUser.getId()).orElse(currentUser);
        return CultivationHelper.calculateForUser(
                freshUser, ordersService.getOrdersByUserId(freshUser.getId()));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public String shopCatalog(@RequestParam(value = "keyword", required = false) String keyword,
                              @RequestParam(value = "categoryId", required = false) Integer categoryId,
                              Model model,
                              HttpSession session) {
        if (keyword != null && keyword.length() > 255) {
            model.addAttribute("errorMessage", "Từ khóa tối đa 255 ký tự.");
            keyword = null;
        }
        if (categoryId != null && (categoryId < 0 || categoryId > 0 && categoriesService.getCategoryById(categoryId) == null)) {
            model.addAttribute("errorMessage", "Thể loại lọc không tồn tại.");
            categoryId = null;
        }
        List<Books> books = booksService.searchAndFilter(keyword, categoryId);
        User currentUser = (User) session.getAttribute("currentUser");

        if (currentUser != null) {
            model.addAttribute("currentRealm", resolveCurrentRealm(session));
        }

        model.addAttribute("books", books);
        model.addAttribute("categories", categoriesService.getAllCategories());
        model.addAttribute("selectedCategory", categoryId);
        model.addAttribute("keyword", keyword);
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("bestSellerBooks", buildBestSellers());
        return "Shop";
    }

    @GetMapping("/book/{id}")
    @Transactional
    public String bookDetail(@PathVariable("id") Integer id,
                             Model model,
                             HttpSession session) {
        Books book = booksService.getById(id);
        if (book == null) {
            return "redirect:/shop";
        }

        User currentUser = (User) session.getAttribute("currentUser");
        CultivationHelper.RealmInfo currentRealm = null;
        if (currentUser != null) {
            currentRealm = resolveCurrentRealm(session);
            model.addAttribute("currentRealm", currentRealm);
        }

        List<Books> relatedBooks = Collections.emptyList();
        if (book.getCategories() != null) {
            relatedBooks = booksService.getBooksByCategory(book.getCategories().getId())
                    .stream()
                    .filter(b -> b.getId() != book.getId())
                    .limit(4)
                    .toList();
        }

        List<ForumPost> bookReviews = forumPostRepository != null
                ? forumPostRepository.findByBookIdAndRatingIsNotNullOrderByCreatedAtDesc(book.getId())
                : Collections.emptyList();
        double avgRating = bookReviews.stream()
                .filter(r -> r.getRating() != null)
                .mapToInt(ForumPost::getRating)
                .average()
                .orElse(0.0);

        Map<Integer, CultivationHelper.RealmInfo> reviewRealmMap = new HashMap<>();
        if (currentUser != null && currentRealm != null) {
            reviewRealmMap.put(currentUser.getId(), currentRealm);
        }
        for (ForumPost r : bookReviews) {
            if (r.getUser() != null) {
                reviewRealmMap.computeIfAbsent(r.getUser().getId(),
                        uid -> CultivationHelper.calculateForUser(r.getUser(), ordersService.getOrdersByUserId(uid)));
            }
        }

        // Lưu lịch sử xem ở cuối để không giữ write-lock trong lúc chạy các câu SELECT trên
        if (currentUser != null) {
            User freshUser = userRepository.findById(currentUser.getId()).orElse(currentUser);
            Optional<ViewHistory> existing = viewHistoryRepository.findByUserIdAndBookId(freshUser.getId(), book.getId());
            ViewHistory history = existing.orElseGet(ViewHistory::new);
            history.setUser(freshUser);
            history.setBook(book);
            history.setViewedAt(LocalDateTime.now());
            viewHistoryRepository.save(history);
        }

        model.addAttribute("book", book);
        model.addAttribute("relatedBooks", relatedBooks);
        model.addAttribute("bookReviews", bookReviews);
        model.addAttribute("reviewCount", bookReviews.size());
        model.addAttribute("avgRating", Math.round(avgRating * 10.0) / 10.0);
        model.addAttribute("reviewRealmMap", reviewRealmMap);
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", currentUser);

        return "BookDetail";
    }

    @PostMapping("/book/{id}/review")
    @Transactional
    public String submitBookReview(@PathVariable("id") Integer id,
                                   @RequestParam("rating") int rating,
                                   @RequestParam("content") String content,
                                   HttpSession session,
                                   RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        Books book = booksService.getById(id);
        if (book == null) {
            return "redirect:/shop";
        }

        String trimmed = content != null ? content.trim() : "";
        if (rating < 1 || rating > 5) {
            redirectAttributes.addFlashAttribute("errorMessage", "Số sao đánh giá phải từ 1 đến 5.");
            return "redirect:/shop/book/" + id + "?reviewed=1";
        }
        if (trimmed.isEmpty() || trimmed.length() > 2000) {
            redirectAttributes.addFlashAttribute("errorMessage", "Nội dung đánh giá từ 1 đến 2000 ký tự.");
            return "redirect:/shop/book/" + id + "?reviewed=1";
        }

        if (forumPostRepository != null) {
            User freshUser = userRepository.findById(currentUser.getId()).orElse(currentUser);
            ForumPost review = new ForumPost();
            review.setUser(freshUser);
            review.setBook(book);
            review.setRating(rating);
            String title = "Đánh giá sách: " + book.getTitle();
            review.setTitle(title.length() > 255 ? title.substring(0, 255) : title);
            review.setContent(trimmed);
            review.setCreatedAt(LocalDateTime.now());
            forumPostRepository.saveAndFlush(review);
            redirectAttributes.addFlashAttribute("successMessage", "Cảm ơn bạn đã gửi đánh giá sản phẩm!");
        }

        return "redirect:/shop/book/" + id + "?reviewed=1";
    }

    @GetMapping("/history")
    public String viewHistory(@RequestParam(value = "page", defaultValue = "1") int page,
                              Model model,
                              HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        int pageIndex = Math.max(0, page - 1);
        Page<ViewHistory> historyPage = viewHistoryRepository.findByUserIdOrderByViewedAtDesc(
                currentUser.getId(), PageRequest.of(pageIndex, 10)
        );

        model.addAttribute("historyPage", historyPage);
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", historyPage.getTotalPages());
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", currentUser);

        return "History";
    }

    @PostMapping("/cart/add")
    public String addToCart(@RequestParam("bookId") Integer bookId,
                            @RequestParam(value = "quantity", defaultValue = "1") int quantity,
                            HttpSession session, RedirectAttributes messages) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<Integer, Integer> cart = getCartFromSession(session);
            Books book = bookId > 0 ? booksService.getById(bookId) : null;
            if (quantity <= 0 || book == null) {
                messages.addFlashAttribute("errorMessage", "Sách hoặc số lượng không hợp lệ.");
            } else {
                long requested = (long) cart.getOrDefault(bookId, 0) + quantity;
                if (requested > book.getQuantity()) {
                    messages.addFlashAttribute("errorMessage", "Sách “" + book.getTitle() + "” chỉ còn " + book.getQuantity() + " cuốn.");
                } else {
                    cart.put(bookId, (int) requested);
                    messages.addFlashAttribute("successMessage", "Đã thêm “" + book.getTitle() + "” vào giỏ.");
                }
            }
        }
        return "redirect:/shop/cart";
    }

    @GetMapping("/cart")
    @Transactional(readOnly = true)
    public String viewCart(Model model, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            var items = cartItems(getCartFromSession(session));
            double totalAmount = items.stream().mapToDouble(CartItem::getSubtotal).sum();
            CultivationHelper.RealmInfo realm = resolveCurrentRealm(session);
            double discountAmount = Math.round(totalAmount * realm.discountPercent / 100.0);
            double finalAmount = Math.max(0, totalAmount - discountAmount);

            model.addAttribute("cartItems", items);
            model.addAttribute("totalAmount", totalAmount);
            model.addAttribute("currentRealm", realm);
            model.addAttribute("realm", realm);
            model.addAttribute("discountAmount", discountAmount);
            model.addAttribute("finalAmount", finalAmount);
            model.addAttribute("cartCheckoutAllowed", canCheckout(items));
            model.addAttribute("cartCount", getCartItemCount(session));
            model.addAttribute("currentUser", session.getAttribute("currentUser"));
        }
        return "Cart";
    }

    @PostMapping("/cart/update")
    public String updateCart(@RequestParam("bookId") Integer bookId, @RequestParam("quantity") int quantity,
                             HttpSession session, RedirectAttributes messages) {
        synchronized (WebUtils.getSessionMutex(session)) {
            String error = applyCartQuantity(getCartFromSession(session), bookId, quantity);
            if (error != null) messages.addFlashAttribute("errorMessage", error);
        }
        return "redirect:/shop/cart";
    }

    private String applyCartQuantity(Map<Integer, Integer> cart, Integer bookId, int quantity) {
        if (quantity < 1) return "Số lượng phải là số nguyên từ 1 trở lên.";
        if (!cart.containsKey(bookId)) return "Sách không có trong giỏ.";
        Books book = booksService.getById(bookId);
        if (book == null) return "Sách không còn tồn tại.";
        if (quantity > book.getQuantity()) return "Sách “" + book.getTitle() + "” chỉ còn " + book.getQuantity() + " cuốn.";
        cart.put(bookId, quantity);
        return null;
    }

    @PostMapping("/cart/quantity")
    @ResponseBody
    @Transactional(readOnly = true)
    public ResponseEntity<CartUpdate> updateCartQuantity(@RequestParam Integer bookId, @RequestParam int quantity,
                                                         HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<Integer, Integer> cart = getCartFromSession(session);
            String error = applyCartQuantity(cart, bookId, quantity);
            List<CartItem> items = cartItems(cart);

            CultivationHelper.RealmInfo realm = resolveCurrentRealm(session);
            double totalAmount = items.stream().mapToDouble(CartItem::getSubtotal).sum();
            double discountAmount = Math.round(totalAmount * realm.discountPercent / 100.0);
            double finalAmount = Math.max(0, totalAmount - discountAmount);

            List<CartLine> lines = items.stream().map(item -> new CartLine(
                    item.getBookId(),
                    item.getQuantity(),
                    item.getStock(),
                    item.getBook() == null ? 0 : item.getBook().getPrice(),
                    item.getSubtotal(),
                    item.isAvailable()
            )).toList();

            CartUpdate result = new CartUpdate(
                    lines, totalAmount, getCartItemCount(session), canCheckout(items),
                    error, realm.discountPercent, discountAmount, finalAmount
            );
            return error == null ? ResponseEntity.ok(result) : ResponseEntity.badRequest().body(result);
        }
    }

    public record CartLine(int bookId, int quantity, int stock, double unitPrice, double subtotal, boolean available) {}

    public record CartUpdate(List<CartLine> items, double totalAmount, long cartCount, boolean checkoutAllowed,
                             String error, int discountPercent, double discountAmount, double finalAmount) {
        public CartUpdate(List<CartLine> items, double totalAmount, long cartCount, boolean checkoutAllowed, String error) {
            this(items, totalAmount, cartCount, checkoutAllowed, error, 0, 0, totalAmount);
        }
    }

    @GetMapping("/cart/remove/{bookId}")
    public String removeFromCart(@PathVariable("bookId") Integer bookId, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            getCartFromSession(session).remove(bookId);
        }
        return "redirect:/shop/cart";
    }

    @GetMapping("/checkout")
    @Transactional(readOnly = true)
    public String showCheckout(Model model, HttpSession session) {
        List<CartItem> cartItems;
        synchronized (WebUtils.getSessionMutex(session)) {
            cartItems = cartItems(getCartFromSession(session));
        }
        if (cartItems.isEmpty()) return "redirect:/shop/cart";
        if (!canCheckout(cartItems)) {
            if (!model.containsAttribute("errorMessage")) model.addAttribute("errorMessage", "Giỏ hàng có sách đã hết, bị xóa hoặc vượt tồn kho. Vui lòng kiểm tra lại.");
            return viewCart(model, session);
        }
        double totalAmount = cartItems.stream().mapToDouble(CartItem::getSubtotal).sum();

        User currentUser = (User) session.getAttribute("currentUser");
        CultivationHelper.RealmInfo realm = resolveCurrentRealm(session);

        double discountAmount = Math.round(totalAmount * realm.discountPercent / 100.0);
        double finalAmount = Math.max(0, totalAmount - discountAmount);

        model.addAttribute("cartItems", cartItems);
        model.addAttribute("totalAmount", totalAmount);
        model.addAttribute("currentRealm", realm);
        model.addAttribute("realm", realm);
        model.addAttribute("discountAmount", discountAmount);
        model.addAttribute("finalAmount", finalAmount);
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", currentUser);

        return "Checkout";
    }

    @PostMapping("/checkout")
    public String processCheckout(@Valid @ModelAttribute("checkoutInput") CustomerForms.Checkout input,
                                  BindingResult errors, Model model, HttpSession session,
                                  RedirectAttributes redirectAttributes) {
        synchronized (WebUtils.getSessionMutex(session)) {
            return submitCheckout(input, errors, model, session, redirectAttributes);
        }
    }

    private String submitCheckout(CustomerForms.Checkout input, BindingResult errors, Model model,
                                  HttpSession session, RedirectAttributes redirectAttributes) {
        Map<Integer, Integer> cart = getCartFromSession(session);
        if (cart.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Kệ sách rỗng!");
            return "redirect:/shop";
        }
        if (errors.hasErrors()) {
            model.addAttribute("fieldErrors", FormRules.errors(errors));
            return showCheckout(model, session);
        }

        User currentUser = (User) session.getAttribute("currentUser");
        Integer userId = null;
        CultivationHelper.RealmInfo realm = CultivationHelper.calculateRealm(0, 0);

        if (currentUser != null) {
            User freshUser = userRepository.findById(currentUser.getId()).orElse(currentUser);
            userId = freshUser.getId();
            realm = CultivationHelper.calculateForUser(freshUser, ordersService.getOrdersByUserId(userId));
        } else {
            Optional<User> defaultUserOpt = userRepository.findByUsername("khachhang");
            if (defaultUserOpt.isPresent()) {
                userId = defaultUserOpt.get().getId();
            }
        }

        String notes = input.getNotes();
        String fullShippingAddress = input.getAddress().strip() + " (Người nhận: " + input.getFullName().strip() + " - SĐT: " + input.getPhone() + ")";
        if (notes != null && !notes.trim().isEmpty()) {
            fullShippingAddress += " [Ghi chú: " + notes.trim() + "]";
        }

        String discountNote = realm.discountPercent > 0 ? " [Ưu đãi " + realm.name + " -" + realm.discountPercent + "%]" : "";
        if (fullShippingAddress.length() + discountNote.length() > FormRules.SHIPPING_LIMIT) {
            errors.rejectValue(notes != null && !notes.isBlank() ? "notes" : "address", "length",
                    "Thông tin giao hàng vượt 255 ký tự khi ghép với họ tên, số điện thoại và ưu đãi. Vui lòng rút gọn.");
            model.addAttribute("fieldErrors", FormRules.errors(errors));
            return showCheckout(model, session);
        }

        try {
            Orders order = ordersService.createOrder(userId, fullShippingAddress + discountNote, new HashMap<>(cart), realm.discountPercent);

            session.removeAttribute("cart");

            redirectAttributes.addFlashAttribute("successMessage", "Đặt hàng thành công!");
            return "redirect:/shop/order-success/" + order.getId();
        } catch (OrderRejectedException e) {
            model.addAttribute("errorMessage", e.getMessage());
            return showCheckout(model, session);
        } catch (RuntimeException e) {
            model.addAttribute("errorMessage", "Không thể tạo đơn hàng. Vui lòng thử lại.");
            return showCheckout(model, session);
        }
    }

    @GetMapping("/order-success/{orderId}")
    public String orderSuccess(@PathVariable("orderId") Integer orderId,
                               Model model,
                               HttpSession session) {
        Orders order = ordersService.getOrderById(orderId);
        if (order == null) {
            return "redirect:/shop";
        }

        model.addAttribute("order", order);
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", session.getAttribute("currentUser"));

        return "OrderSuccess";
    }

    @GetMapping("/my-orders")
    public String myOrders(Model model, HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        List<Orders> orders = ordersService.getOrdersByUserId(currentUser.getId());
        model.addAttribute("orders", orders);
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", currentUser);

        return "MyOrders";
    }

    public record ReviewPreview(String reviewerName, String dateText, int rating, String content) {}

    public static class BestSellerItem {
        private final int id;
        private final String title;
        private final String author;
        private final double price;
        private final int quantity;
        private final String description;
        private final String imageUrl;
        private final Integer categoryId;
        private final String categoryName;
        private final int soldCount;
        private final double avgRating;
        private final int reviewCount;
        private final List<ReviewPreview> reviews;

        public BestSellerItem(Books book, int soldCount, double avgRating, int reviewCount, List<ReviewPreview> reviews) {
            this.id = book.getId();
            this.title = book.getTitle() != null ? book.getTitle() : "";
            this.author = book.getAuthor() != null && !book.getAuthor().isBlank() ? book.getAuthor() : "Chưa rõ tác giả";
            this.price = book.getPrice();
            this.quantity = book.getQuantity();
            this.description = book.getDescription() != null && !book.getDescription().isBlank()
                    ? book.getDescription()
                    : "Cuốn sách đang cập nhật mô tả nội dung chi tiết...";
            this.imageUrl = book.getImageUrl() != null ? book.getImageUrl() : "";
            this.categoryId = book.getCategories() != null ? book.getCategories().getId() : null;
            this.categoryName = book.getCategories() != null ? book.getCategories().getName() : "Khác";
            this.soldCount = soldCount;
            this.avgRating = avgRating;
            this.reviewCount = reviewCount;
            this.reviews = reviews != null ? reviews : Collections.emptyList();
        }

        public int getId() { return id; }
        public String getTitle() { return title; }
        public String getAuthor() { return author; }
        public double getPrice() { return price; }
        public int getQuantity() { return quantity; }
        public String getDescription() { return description; }
        public String getImageUrl() { return imageUrl; }
        public Integer getCategoryId() { return categoryId; }
        public String getCategoryName() { return categoryName; }
        public int getSoldCount() { return soldCount; }
        public double getAvgRating() { return avgRating; }
        public int getReviewCount() { return reviewCount; }
        public List<ReviewPreview> getReviews() { return reviews; }
    }

    private List<BestSellerItem> buildBestSellers() {
        Map<Integer, Integer> soldMap = new HashMap<>();
        if (ordersRepository != null) {
            for (Orders order : ordersRepository.findAll()) {
                String status = order.getStatus() != null ? order.getStatus().trim() : "";
                if ("CANCELLED".equalsIgnoreCase(status) || "Đã hủy".equalsIgnoreCase(status)) {
                    continue;
                }
                if (order.getOrderDetails() != null) {
                    for (OrderDetails detail : order.getOrderDetails()) {
                        if (detail.getBook() != null) {
                            soldMap.merge(detail.getBook().getId(), detail.getQuantity(), Integer::sum);
                        }
                    }
                }
            }
        }

        Map<Integer, List<ForumPost>> reviewMap = new HashMap<>();
        if (forumPostRepository != null) {
            for (ForumPost post : forumPostRepository.findByBookIsNotNullAndRatingIsNotNullOrderByCreatedAtDesc()) {
                if (post.getBook() != null) {
                    reviewMap.computeIfAbsent(post.getBook().getId(), k -> new ArrayList<>()).add(post);
                }
            }
        }

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        List<Books> allBooks = booksService.searchAndFilter(null, null);

        return allBooks.stream()
                .map(book -> {
                    List<ForumPost> postReviews = reviewMap.getOrDefault(book.getId(), Collections.emptyList());
                    double avg = postReviews.stream()
                            .filter(r -> r.getRating() != null)
                            .mapToInt(ForumPost::getRating)
                            .average()
                            .orElse(0.0);
                    double roundedAvg = Math.round(avg * 10.0) / 10.0;
                    List<ReviewPreview> previews = postReviews.stream()
                            .limit(4)
                            .map(r -> new ReviewPreview(
                                    r.getUser() != null && r.getUser().getFullName() != null ? r.getUser().getFullName() : "Độc giả",
                                    r.getCreatedAt() != null ? r.getCreatedAt().format(fmt) : "",
                                    r.getRating() != null ? r.getRating() : 5,
                                    r.getContent() != null ? r.getContent() : ""
                            ))
                            .toList();
                    return new BestSellerItem(book, soldMap.getOrDefault(book.getId(), 0), roundedAvg, postReviews.size(), previews);
                })
                .sorted(Comparator.comparingInt(BestSellerItem::getSoldCount).reversed()
                        .thenComparing(Comparator.comparingDouble(BestSellerItem::getAvgRating).reversed())
                        .thenComparing(Comparator.comparingInt(BestSellerItem::getId).reversed()))
                .toList();
    }

}