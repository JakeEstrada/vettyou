package com.vettyou.tailor;

import java.util.List;

import jakarta.validation.constraints.NotNull;

public record BulletEdit(String employer, String title, String dates, String text, @NotNull List<String> sourceIds) {
}
