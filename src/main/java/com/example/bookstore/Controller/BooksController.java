package com.example.bookstore.Controller;

import jakarta.validation.Valid;
import org.springframework.validation.BindingResult;
import com.example.bookstore.Request.FormRules;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Request.BookRequest;
import com.example.bookstore.Response.BooksReponse;
import com.example.bookstore.Service.BooksService;
import com.example.bookstore.Service.CategoriesService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.math.BigDecimal;

@Controller
@RequestMapping("/books")
public class BooksController {

    @Autowired
    private BooksService booksService;

    @Autowired
    private CategoriesService categoriesService;


    @GetMapping("/hienthi")
    public String hienThi(@RequestParam(value = "keyword", required = false) String keyword,
                          @RequestParam(value = "categoryId", required = false) Integer categoryId,
                          Model model,
                          HttpSession session) {
        if (keyword != null && keyword.length() > 255) {
            model.addAttribute("keywordError", "Từ khóa tối đa 255 ký tự.");
            keyword = null;
        }
        if (categoryId != null && (categoryId < 0 || categoryId > 0 && categoriesService.getCategoryById(categoryId) == null)) {
            model.addAttribute("categoryError", "Thể loại lọc không tồn tại.");
            categoryId = null;
        }
        List<BooksReponse> listBook;
        if ((keyword != null && !keyword.trim().isEmpty()) || (categoryId != null && categoryId > 0)) {
            listBook = booksService.searchAndFilter(keyword, categoryId)
                    .stream()
                    .map(BooksReponse::new)
                    .toList();
        } else {
            listBook = booksService.getAllBooks();
        }

        model.addAttribute("listBook", listBook);
        model.addAttribute("listcategories", categoriesService.getAllCategories());
        model.addAttribute("newBook", new BookRequest());
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedCategory", categoryId);
        model.addAttribute("currentUser", session.getAttribute("currentUser"));

        return "DashBoardBooks";
    }

    @GetMapping("/{id}")
    @ResponseBody
    public BooksReponse getById(@PathVariable int id) {
        Books book = booksService.getById(id);
        return book != null ? new BooksReponse(book) : null;
    }

    @GetMapping("/add")
    public String showAddPage(Model model, HttpSession session) {
        model.addAttribute("newBook", new BookRequest());
        model.addAttribute("listcategories", categoriesService.getAllCategories());
        return "Add/addBooks";
    }

    @PostMapping("/add")
    public String addBooks(@Valid @ModelAttribute("newBook") BookRequest bookRequest, BindingResult errors, Model model,
                           RedirectAttributes redirectAttributes,
                           HttpSession session) {
        validateBook(bookRequest, errors);
        if (errors.hasErrors()) return bookFormError("Add/addBooks", model, errors);
        try {
            booksService.addBooks(bookRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Thêm sách mới thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể thêm sách. Vui lòng kiểm tra thông tin và thử lại.");
        }
        return "redirect:/books/hienthi";
    }

    @GetMapping("/edit/{id}")
    public String showEditPage(@PathVariable("id") int id, Model model, HttpSession session) {
        Books book = booksService.getById(id);
        if (book == null) {
            return "redirect:/books/hienthi";
        }
        BookRequest request = new BookRequest();
        request.setId(book.getId());
        request.setTitle(book.getTitle());
        request.setAuthor(book.getAuthor());
        request.setPrice(BigDecimal.valueOf(book.getPrice()));
        request.setQuantity(book.getQuantity());
        request.setDescription(book.getDescription());
        if (FormRules.safeImageUrl(book.getImageUrl())) request.setImageUrl(book.getImageUrl());
        if (book.getCategories() != null) {
            request.setCategoryId(book.getCategories().getId());
        }

        model.addAttribute("editBook", request);
        model.addAttribute("listcategories", categoriesService.getAllCategories());
        return "EditBook";
    }

    @PostMapping("/update")
    public String updateBooks(@Valid @ModelAttribute("editBook") BookRequest bookRequest, BindingResult errors, Model model,
                              RedirectAttributes redirectAttributes,
                              HttpSession session) {
        validateBook(bookRequest, errors);
        if (bookRequest.getId() <= 0 || booksService.getById(bookRequest.getId()) == null) {
            errors.rejectValue("id", "missing", "Sách cần sửa không còn tồn tại.");
        }
        if (errors.hasErrors()) return bookFormError("EditBook", model, errors);
        try {
            booksService.updateBooks(bookRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật sách thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể cập nhật sách. Vui lòng thử lại.");
        }
        return "redirect:/books/hienthi";
    }

    private void validateBook(BookRequest book, BindingResult errors) {
        if (!errors.hasFieldErrors("categoryId") && categoriesService.getCategoryById(book.getCategoryId()) == null) {
            errors.rejectValue("categoryId", "missing", "Thể loại đã chọn không tồn tại.");
        }
        if (!FormRules.safeImageUrl(book.getImageUrl())) {
            errors.rejectValue("imageUrl", "format", "Nhập URL ảnh HTTP hoặc HTTPS hợp lệ.");
        }
        if (book.getTitle() != null) book.setTitle(book.getTitle().strip());
        if (book.getAuthor() != null) book.setAuthor(book.getAuthor().strip());
        if (book.getImageUrl() != null) book.setImageUrl(book.getImageUrl().strip());
    }

    private String bookFormError(String view, Model model, BindingResult errors) {
        model.addAttribute("listcategories", categoriesService.getAllCategories());
        model.addAttribute("fieldErrors", FormRules.errors(errors));
        return view;
    }

    @GetMapping("/delete/{id}")
    public String removeBooks(@PathVariable("id") Integer id,
                              RedirectAttributes redirectAttributes,
                              HttpSession session) {
        if (id <= 0 || booksService.getById(id) == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Sách cần xóa không tồn tại.");
            return "redirect:/books/hienthi";
        }
        try {
            booksService.deleteBooks(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa sách thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể xóa sách vì sách đã có trong đơn hàng!");
        }
        return "redirect:/books/hienthi";
    }
}
