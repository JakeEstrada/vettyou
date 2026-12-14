package com.vettyou.worker;

import java.util.UUID;

public record WorkItem(UUID id, UUID userId, String kind, String payload, String status, int attempts) {
}
