package com.example.bookstore.Controller;

import jakarta.validation.Valid;
import org.springframework.validation.BindingResult;
import com.example.bookstore.Request.FormRules;

import com.example.bookstore.Entity.Role;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Request.LoginRequest;
import com.example.bookstore.Request.RegisterRequest;
import com.example.bookstore.Response.LoginReponse;
import com.example.bookstore.Service.LoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class LoginController {

    @Autowired
    private LoginService loginService;

    @Autowired
    private UserRepository userRepository;

    @GetMapping("/login")
    public String showLoginForm(@RequestParam(value = "logout", required = false) String logout,
                                @RequestParam(value = "registered", required = false) String registered,
                                @RequestParam(value = "required", required = false) String required,
                                Model model,
                                HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser != null) {
            return redirectByRole(currentUser);
        }

        if (logout != null) {
            model.addAttribute("message", "Bạn đã đăng xuất thành công!");
        }
        if (registered != null) {
            model.addAttribute("message", "Đăng ký thành công! Vui lòng đăng nhập.");
        }
        if (required != null) {
            model.addAttribute("error", "Vui lòng đăng nhập để tiếp tục thanh toán!");
        }

        model.addAttribute("loginRequest", new LoginRequest());
        return "Login";
    }

    @PostMapping("/login")
    public String processLogin(@Valid @ModelAttribute("loginRequest") LoginRequest loginRequest, BindingResult errors,
                               HttpServletRequest request,
                               HttpSession session,
                               Model model) {
        if (errors.hasErrors()) {
            model.addAttribute("fieldErrors", FormRules.errors(errors));
            return "Login";
        }
        String clientIp = request.getRemoteAddr();
        LoginReponse response = loginService.authenticate(loginRequest, clientIp);

        if (!response.isSuccess()) {
            model.addAttribute("error", response.getMessage());
            return "Login";
        }

        User user = response.getUser();
        session.setAttribute("currentUser", user);
        return redirectByRole(user);
    }

    private String redirectByRole(User user) {
        if (Role.hasRole(user, Role.ADMIN)) {
            return "redirect:/books/hienthi";
        }
        if (Role.hasRole(user, Role.STAFF)) {
            return "redirect:/admin/orders";
        }
        return "redirect:/shop";
    }

    @GetMapping("/register")
    public String showRegisterForm(Model model) {
        model.addAttribute("registerRequest", new RegisterRequest());
        return "Register";
    }

    @PostMapping("/register")
    public String processRegister(@Valid @ModelAttribute("registerRequest") RegisterRequest registerRequest, BindingResult errors,
                                  Model model) {
        if (!errors.hasFieldErrors("password") && !errors.hasFieldErrors("confirmPassword")
                && !registerRequest.getPassword().trim().equals(registerRequest.getConfirmPassword().trim())) {
            errors.rejectValue("confirmPassword", "mismatch", "Mật khẩu xác nhận không khớp.");
        }
        if (!errors.hasFieldErrors("username") && userRepository.existsByUsername(registerRequest.getUsername().strip())) {
            errors.rejectValue("username", "duplicate", "Tên đăng nhập đã được sử dụng.");
        }
        String email = registerRequest.getEmail();
        if (!errors.hasFieldErrors("email") && email != null && !email.isBlank()
                && userRepository.existsByEmailIgnoreCase(email.strip())) {
            errors.rejectValue("email", "duplicate", "Email đã được sử dụng.");
        }
        if (errors.hasErrors()) {
            model.addAttribute("fieldErrors", FormRules.errors(errors));
            return "Register";
        }
        LoginReponse response;
        try {
            response = loginService.register(registerRequest);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            model.addAttribute("error", "Tên đăng nhập hoặc email đã được sử dụng.");
            return "Register";
        }

        if (!response.isSuccess()) {
            model.addAttribute("error", response.getMessage());
            return "Register";
        }

        return "redirect:/login?registered=true";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login?logout=true";
    }
}
