package com.example.bookstore.Controller;

import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Service.OrdersService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.example.bookstore.Entity.Role;
import java.util.regex.Pattern;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
@RequestMapping("/admin/users")
public class AdminUsersController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrdersService ordersService;

    private static final Pattern USERNAME_RULE = Pattern.compile("[a-zA-Z0-9_.-]{3,50}");
    private static final Pattern EMAIL_RULE = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    @GetMapping
    @Transactional(readOnly = true)
    public String manageUsers(Model model, HttpSession session) {
        List<User> users = userRepository.findAll();
        Map<Integer, CultivationHelper.RealmInfo> userRealmMap = new HashMap<>();

        for (User u : users) {
            List<Orders> orders = ordersService.getOrdersByUserId(u.getId());
            userRealmMap.put(u.getId(), CultivationHelper.calculateForUser(u, orders));
        }

        model.addAttribute("users", users);
        model.addAttribute("userRealmMap", userRealmMap);
        model.addAttribute("allRealms", CultivationHelper.getAllRealms());
        model.addAttribute("currentUser", session.getAttribute("currentUser"));

        return "AdminUsers";
    }

    @PostMapping("/update-realm")
    @Transactional
    public String updateRealm(@RequestParam("userId") int userId,
                              @RequestParam("customRealm") String customRealm,
                              HttpSession session,
                              RedirectAttributes redirectAttributes) {
        Optional<User> opt = userRepository.findById(userId);
        if (opt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Thành viên không tồn tại.");
            return "redirect:/admin/users";
        }
        if (customRealm == null || (!"AUTO".equalsIgnoreCase(customRealm.strip())
                && !CultivationHelper.getAllRealms().contains(customRealm.strip()))) {
            redirectAttributes.addFlashAttribute("errorMessage", "Cảnh giới đã chọn không hợp lệ.");
            redirectAttributes.addFlashAttribute("invalidRealmUserId", userId);
            return "redirect:/admin/users";
        }
        if (opt.isPresent()) {
            User target = opt.get();
            if (customRealm == null || customRealm.trim().isEmpty() || "AUTO".equalsIgnoreCase(customRealm)) {
                target.setCustomRealm(null);
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã đưa tài khoản \"" + target.getFullName() + "\" về chế độ tính cảnh giới tự động.");
            } else {
                target.setCustomRealm(customRealm.trim());
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã cập nhật cảnh giới của \"" + target.getFullName() + "\" thành " + customRealm + "!");
            }
            userRepository.save(target);


            CultivationHelper.RealmInfo newRealm = CultivationHelper.calculateForUser(
                    target, ordersService.getOrdersByUserId(target.getId()));
            redirectAttributes.addFlashAttribute("levelUpTargetUser", target.getFullName());
            redirectAttributes.addFlashAttribute("levelUpRealm", newRealm);


            User sessionUser = (User) session.getAttribute("currentUser");
            if (sessionUser != null && sessionUser.getId() == target.getId()) {
                session.setAttribute("currentUser", target);
            }
        }
        return "redirect:/admin/users";
    }
    // ===== PB-23: Quản lý nhân viên (chỉ ADMIN, đã chặn bởi AuthInterceptor: /admin/users/**) =====

    @GetMapping("/staff")
    @Transactional(readOnly = true)
    public String listStaff(@RequestParam(value = "q", required = false) String q, Model model, HttpSession session) {
        String keyword = q == null ? "" : q.strip().toLowerCase();
        List<User> staff = userRepository.findAll().stream()
                .filter(u -> Role.hasRole(u, Role.STAFF))
                .filter(u -> keyword.isEmpty()
                        || (u.getUsername() != null && u.getUsername().toLowerCase().contains(keyword))
                        || (u.getFullName() != null && u.getFullName().toLowerCase().contains(keyword)))
                .sorted(java.util.Comparator.comparingInt(User::getId))
                .toList();
        model.addAttribute("staffList", staff);
        model.addAttribute("q", q == null ? "" : q.strip());
        model.addAttribute("currentUser", session.getAttribute("currentUser"));
        return "AdminStaff";
    }

    @PostMapping("/staff/create")
    @Transactional
    public String createStaff(@RequestParam("username") String username,
                              @RequestParam("password") String password,
                              @RequestParam("fullName") String fullName,
                              @RequestParam(value = "email", required = false) String email,
                              RedirectAttributes ra) {
        String u = username == null ? "" : username.strip();
        String pw = password == null ? "" : password.strip();
        String name = fullName == null ? "" : fullName.strip();
        String mail = email == null ? "" : email.strip();

        String error = null;
        if (!USERNAME_RULE.matcher(u).matches()) {
            error = "Tên đăng nhập cần 3–50 ký tự, gồm chữ không dấu, số, dấu chấm, gạch dưới hoặc gạch ngang.";
        } else if (pw.length() < 4 || pw.length() > 255) {
            error = "Mật khẩu cần 4–255 ký tự.";
        } else if (name.isEmpty() || name.length() > 100) {
            error = "Họ tên không được để trống và tối đa 100 ký tự.";
        } else if (!mail.isEmpty() && (mail.length() > 100 || !EMAIL_RULE.matcher(mail).matches())) {
            error = "Email không đúng định dạng.";
        } else if (userRepository.existsByUsername(u)) {
            error = "Tên đăng nhập đã được sử dụng.";
        } else if (!mail.isEmpty() && userRepository.existsByEmailIgnoreCase(mail)) {
            error = "Email đã được sử dụng.";
        }
        if (error != null) {
            ra.addFlashAttribute("errorMessage", error);
            return "redirect:/admin/users/staff";
        }

        User staff = new User();
        staff.setUsername(u);
        staff.setPassword(pw);
        staff.setFullName(name);
        staff.setEmail(mail);
        staff.setRole(Role.STAFF.name());
        staff.setActive(Boolean.TRUE);
        userRepository.save(staff);
        ra.addFlashAttribute("successMessage", "Đã tạo tài khoản nhân viên \"" + u + "\".");
        return "redirect:/admin/users/staff";
    }

    @PostMapping("/staff/update")
    @Transactional
    public String updateStaff(@RequestParam("id") int id,
                              @RequestParam("fullName") String fullName,
                              @RequestParam(value = "email", required = false) String email,
                              @RequestParam(value = "newPassword", required = false) String newPassword,
                              RedirectAttributes ra) {
        User staff = userRepository.findById(id).orElse(null);
        if (staff == null || !Role.hasRole(staff, Role.STAFF)) {
            ra.addFlashAttribute("errorMessage", "Không tìm thấy tài khoản nhân viên.");
            return "redirect:/admin/users/staff";
        }
        String name = fullName == null ? "" : fullName.strip();
        String mail = email == null ? "" : email.strip();
        String pw = newPassword == null ? "" : newPassword.strip();

        String error = null;
        if (name.isEmpty() || name.length() > 100) {
            error = "Họ tên không được để trống và tối đa 100 ký tự.";
        } else if (!mail.isEmpty() && (mail.length() > 100 || !EMAIL_RULE.matcher(mail).matches())) {
            error = "Email không đúng định dạng.";
        } else if (!mail.isEmpty() && userRepository.existsByEmailIgnoreCaseAndIdNot(mail, id)) {
            error = "Email đã được sử dụng.";
        } else if (!pw.isEmpty() && (pw.length() < 4 || pw.length() > 255)) {
            error = "Mật khẩu mới cần 4–255 ký tự.";
        }
        if (error != null) {
            ra.addFlashAttribute("errorMessage", error);
            return "redirect:/admin/users/staff";
        }

        staff.setFullName(name);
        staff.setEmail(mail);
        if (!pw.isEmpty()) {
            staff.setPassword(pw);
        }
        userRepository.save(staff);
        ra.addFlashAttribute("successMessage", "Đã cập nhật nhân viên \"" + staff.getUsername() + "\"."
                + (pw.isEmpty() ? "" : " Mật khẩu đã được đặt lại."));
        return "redirect:/admin/users/staff";
    }

    @PostMapping("/staff/toggle-active")
    @Transactional
    public String toggleStaffActive(@RequestParam("id") int id, RedirectAttributes ra) {
        User staff = userRepository.findById(id).orElse(null);
        if (staff == null || !Role.hasRole(staff, Role.STAFF)) {
            ra.addFlashAttribute("errorMessage", "Chỉ có thể khóa/mở khóa tài khoản nhân viên.");
            return "redirect:/admin/users/staff";
        }
        boolean nowActive = !staff.isActive();
        staff.setActive(nowActive);
        userRepository.save(staff);
        ra.addFlashAttribute("successMessage", (nowActive ? "Đã mở khóa" : "Đã khóa")
                + " tài khoản \"" + staff.getUsername() + "\".");
        return "redirect:/admin/users/staff";
    }
}
