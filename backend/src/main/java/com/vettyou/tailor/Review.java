package com.vettyou.tailor;

import java.util.List;

public record Review(List<Finding> findings, boolean overlookedEvidence) {
}
