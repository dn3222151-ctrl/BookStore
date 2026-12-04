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
public class LoginRequest {
    @NotBlank(message = "Nhập tên đăng nhập.") @Size(max = 50, message = "Tên đăng nhập tối đa 50 ký tự.")
    private String username;
    @NotBlank(message = "Nhập mật khẩu.") @Size(max = 255, message = "Mật khẩu tối đa 255 ký tự.")
    private String password;
    private Boolean remember;
}
