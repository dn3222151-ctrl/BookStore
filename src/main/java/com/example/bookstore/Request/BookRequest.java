package com.example.bookstore.Request;

import jakarta.validation.constraints.*;


import com.example.bookstore.Entity.Categories;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BookRequest {

    private int id;

    @Positive(message = "Chọn thể loại sách.")
    private int categoryId;

    @NotBlank(message = "Nhập tiêu đề sách.") @Size(max = 255, message = "Tiêu đề tối đa 255 ký tự.")
    private String title;

    @Size(max = 150, message = "Tên tác giả tối đa 150 ký tự.")
    private String author;

    @NotNull(message = "Nhập giá bán.") @DecimalMin(value = "0.01", message = "Giá bán phải lớn hơn 0.")
    @Digits(integer = 8, fraction = 2, message = "Giá bán tối đa 99.999.999,99 và có tối đa 2 chữ số thập phân.")
    private BigDecimal price;

    @NotNull(message = "Nhập số lượng tồn kho.")
    @PositiveOrZero(message = "Tồn kho phải là số nguyên không âm.")
    private Integer quantity;

    @Size(max = 10000, message = "Mô tả tối đa 10.000 ký tự.")
    private String description;

    @Size(max = 2048, message = "URL ảnh tối đa 2.048 ký tự.")
    private String imageUrl;

    private Categories categories;
}
