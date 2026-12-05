package com.example.bookstore.Controller;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.ForumComment;
import com.example.bookstore.Entity.ForumPost;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.ForumCommentRepository;
import com.example.bookstore.Repository.ForumPostRepository;
import com.example.bookstore.Service.BooksService;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Service.OrdersService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
@RequestMapping("/forum")
public class ForumController {

    @Autowired
    private ForumPostRepository forumPostRepository;

    @Autowired
    private ForumCommentRepository forumCommentRepository;

    @Autowired
    private OrdersService ordersService;

    @Autowired(required = false)
    private BooksService booksService;

    private static final int CONTENT_LIMIT = 10000;

    @GetMapping
    @Transactional(readOnly = true)
    public String viewForum(@RequestParam(value = "tab", defaultValue = "all") String tab,
                            Model model,
                            HttpSession session) {
        List<ForumPost> posts;
        String activeTab;
        if ("reviews".equalsIgnoreCase(tab)) {
            activeTab = "reviews";
            posts = forumPostRepository.findByBookIsNotNullAndRatingIsNotNullOrderByCreatedAtDesc();
        } else if ("general".equalsIgnoreCase(tab)) {
            activeTab = "general";
            posts = forumPostRepository.findByBookIsNullOrderByCreatedAtDesc();
        } else {
            activeTab = "all";
            posts = forumPostRepository.findAllByOrderByCreatedAtDesc();
        }

        Map<Integer, CultivationHelper.RealmInfo> userRealmMap = new HashMap<>();
        for (ForumPost p : posts) {
            if (p.getUser() != null) {
                userRealmMap.computeIfAbsent(p.getUser().getId(),
                        id -> CultivationHelper.calculateForUser(p.getUser(), ordersService.getOrdersByUserId(id)));
            }
            if (p.getComments() != null) {
                for (ForumComment c : p.getComments()) {
                    if (c.getUser() != null) {
                        userRealmMap.computeIfAbsent(c.getUser().getId(),
                                id -> CultivationHelper.calculateForUser(c.getUser(), ordersService.getOrdersByUserId(id)));
                    }
                }
            }
        }

        model.addAttribute("posts", posts);
        model.addAttribute("activeTab", activeTab);
        model.addAttribute("allBooks", booksService != null ? booksService.searchAndFilter(null, null) : Collections.emptyList());
        model.addAttribute("userRealmMap", userRealmMap);
        model.addAttribute("currentUser", session.getAttribute("currentUser"));

        return "Forum";
    }

    @PostMapping("/post")
    public String createPost(@RequestParam("title") String title,
                             @RequestParam("content") String content,
                             @RequestParam(value = "bookId", required = false) Integer bookId,
                             @RequestParam(value = "rating", required = false) Integer rating,
                             HttpSession session,
                             RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        String safeTitle = title != null ? title : "";
        String safeContent = content != null ? content : "";

        Map<String, String> errors = new HashMap<>();
        if (safeTitle.isBlank() || safeTitle.length() > 255) {
            errors.put("title", "Nhập tiêu đề dài từ 1 đến 255 ký tự.");
        }
        if (safeContent.isBlank() || safeContent.length() > CONTENT_LIMIT) {
            errors.put("content", "Nhập nội dung dài từ 1 đến 10.000 ký tự.");
        }

        Books selectedBook = null;
        if (bookId != null && bookId > 0 && booksService != null) {
            selectedBook = booksService.getById(bookId);
            if (selectedBook == null) {
                errors.put("bookId", "Cuốn sách được chọn không tồn tại.");
            } else if (rating != null && (rating < 1 || rating > 5)) {
                errors.put("rating", "Số sao đánh giá phải từ 1 đến 5.");
            }
        }

        if (!errors.isEmpty()) {
            redirectAttributes.addFlashAttribute("postErrors", errors);
            redirectAttributes.addFlashAttribute("postTitle", safeTitle.length() <= 255 ? safeTitle : "");
            redirectAttributes.addFlashAttribute("postContent", safeContent.length() <= CONTENT_LIMIT ? safeContent : "");
            redirectAttributes.addFlashAttribute("postBookId", bookId);
            redirectAttributes.addFlashAttribute("postRating", rating);
            return "redirect:/forum";
        }

        ForumPost post = new ForumPost();
        post.setUser(currentUser);
        post.setTitle(safeTitle.trim());
        post.setContent(safeContent.trim());
        post.setCreatedAt(LocalDateTime.now());

        if (selectedBook != null) {
            post.setBook(selectedBook);
            post.setRating(rating != null ? rating : 5);
        }

        forumPostRepository.save(post);

        redirectAttributes.addFlashAttribute("successMessage",
                selectedBook != null ? "Đăng bài đánh giá sách thành công!" : "Đăng bài thảo luận thành công!");
        return "redirect:/forum";
    }

    @PostMapping("/comment")
    public String addComment(@RequestParam("postId") int postId,
                             @RequestParam("content") String content,
                             HttpSession session,
                             RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        Optional<ForumPost> postOpt = forumPostRepository.findById(postId);
        if (postOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Bài viết không còn tồn tại.");
            return "redirect:/forum";
        }

        String safeContent = content != null ? content : "";
        if (safeContent.isBlank() || safeContent.length() > CONTENT_LIMIT) {
            redirectAttributes.addFlashAttribute("commentPostId", postId);
            redirectAttributes.addFlashAttribute("commentError", "Nhập bình luận dài từ 1 đến 10.000 ký tự.");
            redirectAttributes.addFlashAttribute("commentContent", safeContent.length() <= CONTENT_LIMIT ? safeContent : "");
            return "redirect:/forum";
        }

        ForumComment comment = new ForumComment();
        comment.setPost(postOpt.get());
        comment.setUser(currentUser);
        comment.setContent(safeContent.trim());
        comment.setCreatedAt(LocalDateTime.now());
        forumCommentRepository.save(comment);
        return "redirect:/forum";
    }

    @PostMapping("/post/delete/{id}")
    public String deletePost(@PathVariable("id") int id,
                             HttpSession session,
                             RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login";
        }

        Optional<ForumPost> postOpt = forumPostRepository.findById(id);
        if (postOpt.isPresent()) {
            ForumPost post = postOpt.get();
            boolean isOwner = post.getUser() != null && post.getUser().getId() == currentUser.getId();
            boolean isAdmin = currentUser.getRole() != null && "ADMIN".equalsIgnoreCase(currentUser.getRole().trim());
            if (isOwner || isAdmin) {
                forumPostRepository.delete(post);
                redirectAttributes.addFlashAttribute("successMessage", "Đã xóa bài viết!");
            }
        }
        return "redirect:/forum";
    }
}