package com.example.bookstore.Request;

import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {
    @NotBlank(message = "Nhập tên đăng nhập.")
    @Pattern(regexp = "[a-zA-Z0-9_.-]{3,50}", message = "Tên đăng nhập cần 3–50 ký tự, gồm chữ không dấu, số, dấu chấm, gạch dưới hoặc gạch ngang.")
    private String username;
    @NotBlank(message = "Nhập mật khẩu.")
    @Size(min = 4, max = 255, message = "Mật khẩu cần 4–255 ký tự.")
    private String password;
    @NotBlank(message = "Nhập mật khẩu.")
    @Size(min = 4, max = 255, message = "Mật khẩu cần 4–255 ký tự.")
    private String confirmPassword;
    @NotBlank(message = "Nhập họ và tên.")
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự.")
    @Pattern(regexp = FormRules.NAME, message = "Họ tên chỉ gồm chữ cái và dấu ngăn cách hợp lệ.")
    private String fullName;
    @Email(message = "Email không đúng định dạng.")
    @Size(max = 100, message = "Email tối đa 100 ký tự.")
    private String email;
}

