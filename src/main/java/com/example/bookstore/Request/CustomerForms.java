package com.example.bookstore.Request;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

public final class CustomerForms {
    private CustomerForms() {}

    @Getter @Setter
    public static class Profile {
        @NotBlank(message = "Nhập họ và tên.")
        @Size(max = 100, message = "Họ tên tối đa 100 ký tự.")
        @Pattern(regexp = FormRules.NAME, message = "Nhập họ tên hợp lệ bằng chữ cái.")
        private String fullName;

        @NotBlank(message = "Nhập địa chỉ email.")
        @Email(message = "Email không đúng định dạng.")
        @Size(max = 100, message = "Email tối đa 100 ký tự.")
        private String email;
    }

    @Getter @Setter
    public static class Password {
        @NotBlank(message = "Nhập mật khẩu hiện tại.")
        @Size(max = 255, message = "Mật khẩu tối đa 255 ký tự.")
        private String oldPassword;

        @NotBlank(message = "Nhập mật khẩu mới.")
        @Size(min = 4, max = 255, message = "Mật khẩu mới cần 4–255 ký tự.")
        private String newPassword;

        @NotBlank(message = "Xác nhận mật khẩu mới.")
        @Size(max = 255, message = "Mật khẩu tối đa 255 ký tự.")
        private String confirmPassword;
    }

    @Getter @Setter
    public static class Checkout {
        @NotBlank(message = "Nhập họ tên người nhận.")
        @Size(max = 100, message = "Họ tên tối đa 100 ký tự.")
        @Pattern(regexp = FormRules.NAME, message = "Nhập họ tên hợp lệ bằng chữ cái.")
        private String fullName;

        @NotBlank(message = "Nhập số điện thoại.")
        @Pattern(regexp = FormRules.PHONE, message = "Nhập số di động Việt Nam hợp lệ, ví dụ 0912345678 hoặc +84912345678.")
        private String phone;

        @NotBlank(message = "Nhập địa chỉ giao hàng.")
        @Size(max = FormRules.SHIPPING_LIMIT, message = "Địa chỉ giao hàng tối đa 255 ký tự.")
        private String address;

        @Size(max = FormRules.SHIPPING_LIMIT, message = "Ghi chú tối đa 255 ký tự.")
        private String notes;
    }
}

