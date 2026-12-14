package com.vettyou.mail;

import jakarta.validation.constraints.NotBlank;

public record MailCategoryRequest(@NotBlank(message = "Choose a label") String category) {
}
