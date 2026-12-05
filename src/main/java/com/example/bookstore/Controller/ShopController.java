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

import java.time.LocalDateTime;
import java.math.BigDecimal;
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

    private OrderPricing.Quote quote(List<CartItem> items, User customer) {
        var realm = customer == null ? CultivationHelper.calculateRealm(0, 0)
                : CultivationHelper.calculateForUser(customer, ordersService.getOrdersByUserId(customer.getId()));
        return OrderPricing.quote(items, realm.name, realm.discountPercent);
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
            User freshUser = userRepository.findById(currentUser.getId()).orElse(currentUser);
            model.addAttribute("currentRealm", CultivationHelper.calculateForUser(
                    freshUser, ordersService.getOrdersByUserId(freshUser.getId())));
        }

        model.addAttribute("books", books);
        model.addAttribute("categories", categoriesService.getAllCategories());
        model.addAttribute("selectedCategory", categoryId);
        model.addAttribute("keyword", keyword);
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", currentUser);

        return "Shop";
    }

    @GetMapping("/book/{id}")
    public String bookDetail(@PathVariable("id") Integer id,
                             Model model,
                             HttpSession session) {
        Books book = booksService.getById(id);
        if (book == null) {
            return "redirect:/shop";
        }

        // Lưu lịch sử xem nếu đã đăng nhập
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser != null) {
            Optional<ViewHistory> existing = viewHistoryRepository.findByUserIdAndBookId(currentUser.getId(), book.getId());
            ViewHistory history = existing.orElseGet(ViewHistory::new);
            history.setUser(currentUser);
            history.setBook(book);
            history.setViewedAt(LocalDateTime.now());
            viewHistoryRepository.save(history);
        }

        List<Books> relatedBooks = Collections.emptyList();
        if (book.getCategories() != null) {
            relatedBooks = booksService.getBooksByCategory(book.getCategories().getId())
                    .stream()
                    .filter(b -> b.getId() != book.getId())
                    .limit(4)
                    .toList();
        }

        model.addAttribute("book", book);
        model.addAttribute("relatedBooks", relatedBooks);
        model.addAttribute("cartCount", getCartItemCount(session));
        model.addAttribute("currentUser", currentUser);

        return "BookDetail";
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
    public String viewCart(Model model, HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            var items = cartItems(getCartFromSession(session));
            model.addAttribute("cartItems", items);
            model.addAttribute("quote", quote(items, authenticatedCustomer(session)));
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
}
