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
import com.example.bookstore.Service.OrderPricing;
import org.springframework.web.util.WebUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.example.bookstore.Entity.OrderDetails;
import com.example.bookstore.Repository.OrdersRepository;

import com.example.bookstore.Entity.ForumPost;
import com.example.bookstore.Repository.ForumPostRepository;
import java.time.format.DateTimeFormatter;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.net.URI;
import java.util.*;

import static com.example.bookstore.Controller.LoginController.ORDER_CANCEL_TOKEN;
import static com.example.bookstore.Controller.LoginController.RESUME_CHECKOUT;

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

    private CultivationHelper.RealmInfo resolveCurrentRealm(User customer) {
        return customer == null ? CultivationHelper.calculateRealm(0, 0)
                : CultivationHelper.calculateForUser(customer, ordersService.getOrdersByUserId(customer.getId()));
    }

    private OrderPricing.Quote quote(List<CartItem> items, User customer) {
        var realm = resolveCurrentRealm(customer);
        return OrderPricing.quote(items, realm.name, realm.discountPercent);
    }

    private void addProductPricing(Model model, CultivationHelper.RealmInfo realm, List<Books> books) {
        Map<Integer, OrderPricing.Quote> productPrices = new HashMap<>();
        for (Books book : books) {
            productPrices.put(book.getId(), productQuote(book, realm));
        }
        model.addAttribute("currentRealm", realm);
        model.addAttribute("productPrices", productPrices);
    }

    private OrderPricing.Quote productQuote(Books book, CultivationHelper.RealmInfo realm) {
        var item = new CartItem(book.getId(), book, 1);
        return OrderPricing.quote(List.of(item), realm.name, realm.discountPercent);
    }

    private User authenticatedCustomer(HttpSession session) {
        if (session.getAttribute("currentUser") instanceof User principal) {
            User customer = userRepository.findById(principal.getId()).orElse(null);
            if (customer != null) return customer;
            session.removeAttribute("currentUser");
            session.removeAttribute("checkoutConfirmation");
            session.removeAttribute(ORDER_CANCEL_TOKEN);
        }
        return null;
    }

    private String requireCheckoutLogin(HttpSession session) {
        session.removeAttribute("checkoutConfirmation");
        session.setAttribute(RESUME_CHECKOUT, true);
        return "redirect:/login?required=true";
    }

    // Giữ tương thích với các unit test gọi shopCatalog 4 tham số
    public String shopCatalog(String keyword, Integer categoryId, Model model, HttpSession session) {
        return shopCatalog(keyword, categoryId, 1, "default", model, session);
    }

    @GetMapping
    @Transactional(readOnly = true)
    public String shopCatalog(@RequestParam(value = "keyword", required = false) String keyword,
                              @RequestParam(value = "categoryId", required = false) Integer categoryId,
                              @RequestParam(value = "page", defaultValue = "1") int page,
                              @RequestParam(value = "sort", defaultValue = "default") String sort,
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

        List<Books> filteredBooks = new ArrayList<>(booksService.searchAndFilter(keyword, categoryId));

        if ("price_asc".equals(sort)) {
            filteredBooks.sort(Comparator.comparingDouble(Books::getPrice));
        } else if ("price_desc".equals(sort)) {
            filteredBooks.sort(Comparator.comparingDouble(Books::getPrice).reversed());
        } else if ("newest".equals(sort)) {
            filteredBooks.sort(Comparator.comparingInt(Books::getId).reversed());
        }

        int pageSize = 8;
        int totalBooks = filteredBooks.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) totalBooks / pageSize));
        int currentPage = Math.max(1, Math.min(page, totalPages));
        int fromIndex = (currentPage - 1) * pageSize;
        int toIndex = Math.min(fromIndex + pageSize, totalBooks);
        List<Books> pagedBooks = filteredBooks.subList(fromIndex, toIndex);

        User currentUser = authenticatedCustomer(session);
        var currentRealm = resolveCurrentRealm(currentUser);
        addProductPricing(model, currentRealm, pagedBooks);

        List<BestSellerItem> bestSellers = buildBestSellers(currentRealm);

        Map<Integer, String> categoryThumbs = new HashMap<>();
        for (BestSellerItem item : bestSellers) {
            if (item.getCategoryId() != null
                    && !categoryThumbs.containsKey(item.getCategoryId())
                    && item.getImageUrl() != null && !item.getImageUrl().isBlank()) {
                categoryThumbs.put(item.getCategoryId(), item.getImageUrl());
            }
        }

        List<BestSellerItem> flashSaleBooks = bestSellers.stream()
                .filter(b -> b.getQuantity() > 0)
                .limit(5)
                .toList();
        List<BestSellerItem> trendingBooks = bestSellers.stream().limit(8).toList();
        List<BestSellerItem> newArrivalBooks = bestSellers.stream()
                .sorted(Comparator.comparingInt(BestSellerItem::getId).reversed())
                .limit(8)
                .toList();

        model.addAttribute("books", pagedBooks);
        model.addAttribute("totalBooks", totalBooks);
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("sort", sort);
        model.addAttribute("categories", categoriesService.getAllCategories());
        model.addAttribute("selectedCategory", categoryId);
        model.addAttribute("keyword", keyword);
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("bestSellerBooks", bestSellers);
        model.addAttribute("flashSaleBooks", flashSaleBooks);
        model.addAttribute("trendingBooks", trendingBooks);
        model.addAttribute("newArrivalBooks", newArrivalBooks);
        model.addAttribute("categoryThumbs", categoryThumbs);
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

        User currentUser = authenticatedCustomer(session);
        var currentRealm = resolveCurrentRealm(currentUser);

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
        if (currentUser != null) {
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
            Optional<ViewHistory> existing = viewHistoryRepository.findByUserIdAndBookId(currentUser.getId(), book.getId());
            ViewHistory history = existing.orElseGet(ViewHistory::new);
            history.setUser(currentUser);
            history.setBook(book);
            history.setViewedAt(LocalDateTime.now());
            viewHistoryRepository.save(history);
        }

        model.addAttribute("book", book);
        model.addAttribute("relatedBooks", relatedBooks);
        List<Books> displayedBooks = new ArrayList<>(relatedBooks);
        displayedBooks.add(book);
        addProductPricing(model, currentRealm, displayedBooks);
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
        User currentUser = authenticatedCustomer(session);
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
            ForumPost review = new ForumPost();
            review.setUser(currentUser);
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

    private record AddToCartResult(boolean success, String message) {}

    /** Logic thêm sách vào giỏ dùng chung cho form thường và cho yêu cầu AJAX. */
    private AddToCartResult addBookToCart(Integer bookId, int quantity, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<Integer, Integer> cart = getCartFromSession(session);
            Books book = bookId > 0 ? booksService.getById(bookId) : null;
            if (quantity <= 0 || book == null) {
                return new AddToCartResult(false, "Sách hoặc số lượng không hợp lệ.");
            }
            long requested = (long) cart.getOrDefault(bookId, 0) + quantity;
            if (requested > book.getQuantity()) {
                return new AddToCartResult(false, "Sách “" + book.getTitle() + "” chỉ còn " + book.getQuantity() + " cuốn.");
            }
            cart.put(bookId, (int) requested);
            return new AddToCartResult(true, "Đã thêm “" + book.getTitle() + "” vào giỏ.");
        }
    }

    /** Dự phòng khi trình duyệt không chạy JavaScript: gửi form thường rồi quay lại trang đang xem. */
    @PostMapping("/cart/add")
    public String addToCart(@RequestParam("bookId") Integer bookId,
                            @RequestParam(value = "quantity", defaultValue = "1") int quantity,
                            HttpServletRequest request, HttpSession session, RedirectAttributes messages) {
        AddToCartResult result = addBookToCart(bookId, quantity, session);
        messages.addFlashAttribute(result.success() ? "successMessage" : "errorMessage", result.message());
        // Ở lại trang đang xem để khách tiếp tục chọn sách; chỉ mở giỏ khi bấm vào biểu tượng giỏ hàng.
        return "redirect:" + returnPathAfterAddToCart(request);
    }

    /** Thêm vào giỏ bằng AJAX: không tải lại trang, trả về thông báo và số sách trong giỏ. */
    @PostMapping("/cart/add-ajax")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> addToCartAjax(@RequestParam("bookId") Integer bookId,
                                                             @RequestParam(value = "quantity", defaultValue = "1") int quantity,
                                                             HttpSession session) {
        AddToCartResult result = addBookToCart(bookId, quantity, session);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", result.success());
        body.put("message", result.message());
        body.put("cartCount", getCartItemCount(session));
        return ResponseEntity.ok(body);
    }

    /**
     * Lấy lại đường dẫn trang khách vừa bấm "Thêm vào giỏ" (từ header Referer), giữ nguyên bộ lọc và trang.
     * Chỉ chấp nhận trang cùng host và nằm dưới /shop (trừ giỏ hàng và thanh toán), tránh chuyển hướng ra ngoài.
     */
    private String returnPathAfterAddToCart(HttpServletRequest request) {
        String fallback = "/shop";
        String referer = request.getHeader("Referer");
        if (referer == null || referer.isBlank()) {
            return fallback;
        }
        try {
            URI uri = URI.create(referer.trim());
            if (uri.getHost() != null && !uri.getHost().equalsIgnoreCase(request.getServerName())) {
                return fallback;
            }
            String path = uri.getRawPath();
            if (path == null || !(path.equals("/shop") || path.startsWith("/shop/"))
                    || path.startsWith("/shop/cart") || path.startsWith("/shop/checkout")) {
                return fallback;
            }
            String query = uri.getRawQuery();
            return query == null || query.isBlank() ? path : path + "?" + query;
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    @GetMapping("/cart")
    @Transactional(readOnly = true)
    public String viewCart(@RequestParam(value = "keyword", required = false) String keyword,
                           Model model, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<Integer, Integer> cart = getCartFromSession(session);
            var items = cartItems(cart);
            model.addAttribute("cartItems", items);
            model.addAttribute("quote", quote(items, authenticatedCustomer(session)));
            model.addAttribute("cartCheckoutAllowed", canCheckout(items));
            model.addAttribute("cartCount", getCartItemCount(session));
            model.addAttribute("currentUser", session.getAttribute("currentUser"));
            addCartSuggestions(model, cart, keyword);
        }
        return "Cart";
    }

    public String viewCart(Model model, HttpSession session) {
        return viewCart(null, model, session);
    }

    /** Bỏ dấu tiếng Việt + đưa về chữ thường để tìm "rung" vẫn ra "Rừng". */
    private static String fold(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
    }

    /** Sách còn hàng và chưa có trong giỏ, để khách thêm tiếp ngay tại trang giỏ hàng. */
    private void addCartSuggestions(Model model, Map<Integer, Integer> cart, String keyword) {
        if (keyword != null && keyword.length() > 255) {
            model.addAttribute("suggestionError", "Từ khóa tối đa 255 ký tự.");
            keyword = null;
        }
        String needle = fold(keyword == null ? "" : keyword.trim());
        List<Books> suggestions = booksService.searchAndFilter(null, null).stream()
                .filter(b -> b.getQuantity() > 0 && b.getPrice() > 0 && !cart.containsKey(b.getId()))
                .filter(b -> needle.isEmpty() || fold(b.getTitle()).contains(needle) || fold(b.getAuthor()).contains(needle))
                .limit(12)
                .toList();
        model.addAttribute("suggestedBooks", suggestions);
        model.addAttribute("suggestKeyword", keyword);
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
            List<CartLine> lines = items.stream().map(item -> new CartLine(item.getBookId(), item.getQuantity(),
                    item.getStock(), item.getUnitPrice(), item.getSubtotal(), item.isAvailable())).toList();
            CartUpdate result = new CartUpdate(lines, quote(items, authenticatedCustomer(session)),
                    getCartItemCount(session), canCheckout(items), error);
            return error == null ? ResponseEntity.ok(result) : ResponseEntity.badRequest().body(result);
        }
    }

    public record CartLine(int bookId, int quantity, int stock, BigDecimal unitPrice, BigDecimal subtotal, boolean available) {}

    public record CartUpdate(List<CartLine> items, OrderPricing.Quote quote, long cartCount, boolean checkoutAllowed, String error) {}

    private record CheckoutConfirmation(String token, int customerId, OrderPricing.Quote quote) {}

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
        synchronized (WebUtils.getSessionMutex(session)) {
            User customer = authenticatedCustomer(session);
            if (customer == null) return requireCheckoutLogin(session);
            return checkoutPage(model, session, customer);
        }
    }

    private String checkoutPage(Model model, HttpSession session, User customer) {
        var cartItems = cartItems(getCartFromSession(session));
        session.removeAttribute("checkoutConfirmation");
        if (cartItems.isEmpty()) return "redirect:/shop/cart";
        if (!canCheckout(cartItems)) {
            if (!model.containsAttribute("errorMessage")) model.addAttribute("errorMessage", "Giỏ hàng có sách đã hết, bị xóa hoặc vượt tồn kho. Vui lòng kiểm tra lại.");
            return viewCart(model, session);
        }
        var quote = quote(cartItems, customer);
        var confirmation = new CheckoutConfirmation(UUID.randomUUID().toString(), customer.getId(), quote);
        session.setAttribute("checkoutConfirmation", confirmation);
        model.addAttribute("cartItems", cartItems);
        model.addAttribute("quote", quote);
        model.addAttribute("checkoutToken", confirmation.token());
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", customer);

        return "Checkout";
    }

    @PostMapping("/checkout")
    public String processCheckout(@Valid @ModelAttribute("checkoutInput") CustomerForms.Checkout input,
                                  BindingResult errors, @RequestParam(required = false) String checkoutToken,
                                  Model model, HttpSession session,
                                  RedirectAttributes redirectAttributes) {
        synchronized (WebUtils.getSessionMutex(session)) {
            User customer = authenticatedCustomer(session);
            if (customer == null) return requireCheckoutLogin(session);
            return submitCheckout(input, errors, checkoutToken, model, session, redirectAttributes, customer);
        }
    }

    private String submitCheckout(CustomerForms.Checkout input, BindingResult errors, String checkoutToken, Model model,
                                  HttpSession session, RedirectAttributes redirectAttributes, User customer) {
        Map<Integer, Integer> cart = getCartFromSession(session);
        if (cart.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Kệ sách rỗng!");
            return "redirect:/shop";
        }
        if (errors.hasErrors()) {
            model.addAttribute("fieldErrors", FormRules.errors(errors));
            return checkoutPage(model, session, customer);
        }

        var confirmation = (CheckoutConfirmation) session.getAttribute("checkoutConfirmation");
        if (confirmation == null || !confirmation.token().equals(checkoutToken)
                || confirmation.customerId() != customer.getId()) {
            model.addAttribute("errorMessage", "Phiên xác nhận đã thay đổi. Vui lòng kiểm tra lại và xác nhận số tiền hiện tại.");
            return checkoutPage(model, session, customer);
        }

        String notes = input.getNotes();
        String fullShippingAddress = input.getAddress().strip() + " (Người nhận: " + input.getFullName().strip() + " - SĐT: " + input.getPhone() + ")";
        if (notes != null && !notes.trim().isEmpty()) {
            fullShippingAddress += " [Ghi chú: " + notes.trim() + "]";
        }

        if (fullShippingAddress.length() + confirmation.quote().discountNote().length() > FormRules.SHIPPING_LIMIT) {
            errors.rejectValue(notes != null && !notes.isBlank() ? "notes" : "address", "length",
                    "Thông tin giao hàng vượt 255 ký tự khi ghép với họ tên, số điện thoại và ưu đãi. Vui lòng rút gọn.");
            model.addAttribute("fieldErrors", FormRules.errors(errors));
            return checkoutPage(model, session, customer);
        }

        try {
            Orders order = ordersService.confirmOrder(customer.getId(), fullShippingAddress, new HashMap<>(cart), confirmation.quote());

            session.removeAttribute("cart");
            session.removeAttribute("checkoutConfirmation");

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
        return customerOrderPage(orderId, model, session, "OrderSuccess");
    }

    @GetMapping("/orders/{orderId}")
    public String customerOrderDetail(@PathVariable Integer orderId, Model model, HttpSession session) {
        model.addAttribute("customerOrderView", true);
        return customerOrderPage(orderId, model, session, "OrderDetail");
    }

    private String customerOrderPage(Integer orderId, Model model, HttpSession session, String view) {
        synchronized (WebUtils.getSessionMutex(session)) {
            User customer = authenticatedCustomer(session);
            if (customer == null) return "redirect:/login?required=true";
            Orders order = ordersService.getCustomerOrder(orderId, customer.getId());
            if (order == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng.");
            model.addAttribute("order", order);
            model.addAttribute("cartCount", getCartItemCount(session));
            model.addAttribute("currentUser", customer);
            return view;
        }
    }

    @GetMapping("/my-orders")
    public String myOrders(Model model, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            User customer = authenticatedCustomer(session);
            if (customer == null) return "redirect:/login?required=true";
            String token = (String) session.getAttribute(ORDER_CANCEL_TOKEN);
            if (token == null) {
                token = UUID.randomUUID().toString();
                session.setAttribute(ORDER_CANCEL_TOKEN, token);
            }
            model.addAttribute("orders", ordersService.getOrdersByUserId(customer.getId()));
            model.addAttribute("cancelToken", token);
            model.addAttribute("cartCount", getCartItemCount(session));
            model.addAttribute("currentUser", customer);
            return "MyOrders";
        }
    }

    @PostMapping("/orders/{orderId}/cancel")
    public String cancelCustomerOrder(@PathVariable Integer orderId, @RequestParam(required = false) String cancelToken,
                                      HttpSession session, RedirectAttributes messages) {
        synchronized (WebUtils.getSessionMutex(session)) {
            User customer = authenticatedCustomer(session);
            if (customer == null) return "redirect:/login?required=true";
            if (cancelToken == null || !cancelToken.equals(session.getAttribute(ORDER_CANCEL_TOKEN))) {
                messages.addFlashAttribute("errorMessage", "Không thể xác thực yêu cầu hủy. Vui lòng thử lại từ lịch sử đơn hàng.");
                return "redirect:/shop/my-orders";
            }
            try {
                ordersService.cancelCustomerOrder(orderId, customer.getId());
                messages.addFlashAttribute("successMessage", "Đã hủy đơn hàng #" + orderId + " thành công.");
            } catch (OrderRejectedException e) {
                messages.addFlashAttribute("errorMessage", e.getMessage());
            } catch (org.springframework.dao.DataAccessException | org.springframework.transaction.TransactionException e) {
                messages.addFlashAttribute("errorMessage", "Chưa thể hủy đơn hàng. Vui lòng kiểm tra trạng thái và thử lại.");
            }
            return "redirect:/shop/my-orders";
        }
    }

    public record ReviewPreview(String reviewerName, String dateText, int rating, String content) {}

    public static class BestSellerItem {
        private final int id;
        private final String title;
        private final String author;
        private final double price;
        private final OrderPricing.Quote quote;
        private final int quantity;
        private final String description;
        private final String imageUrl;
        private final Integer categoryId;
        private final String categoryName;
        private final int soldCount;
        private final double avgRating;
        private final int reviewCount;
        private final List<ReviewPreview> reviews;

        public BestSellerItem(Books book, OrderPricing.Quote quote, int soldCount, double avgRating,
                              int reviewCount, List<ReviewPreview> reviews) {
            this.id = book.getId();
            this.title = book.getTitle() != null ? book.getTitle() : "";
            this.author = book.getAuthor() != null && !book.getAuthor().isBlank() ? book.getAuthor() : "Chưa rõ tác giả";
            this.price = book.getPrice();
            this.quote = quote;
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
        public OrderPricing.Quote getQuote() { return quote; }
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

    private List<BestSellerItem> buildBestSellers(CultivationHelper.RealmInfo realm) {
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
                    return new BestSellerItem(book, productQuote(book, realm), soldMap.getOrDefault(book.getId(), 0),
                            roundedAvg, postReviews.size(), previews);
                })
                .sorted(Comparator.comparingInt(BestSellerItem::getSoldCount).reversed()
                        .thenComparing(Comparator.comparingDouble(BestSellerItem::getAvgRating).reversed())
                        .thenComparing(Comparator.comparingInt(BestSellerItem::getId).reversed()))
                .toList();
    }

}