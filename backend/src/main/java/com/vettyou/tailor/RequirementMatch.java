package com.vettyou.tailor;

import java.util.List;

public record RequirementMatch(String requirementId, String support, String explanation, List<CitedLine> evidence) {
}
