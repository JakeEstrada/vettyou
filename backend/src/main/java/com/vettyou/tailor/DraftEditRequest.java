package com.vettyou.tailor;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record DraftEditRequest(@NotNull @Valid List<BulletEdit> bullets) {
}
