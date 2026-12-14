package com.vettyou.resumes;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Where each printed bullet came from: the saved line, the version of the source that holds it, and whether the person
 * confirmed it. Every query is scoped to the account that owns the resume.
 */
@Component
class EvidenceTrail {

	static final String CONFIRMED = "confirmed";

	static final String UNCONFIRMED = "unconfirmed";

	static final String REJECTED = "rejected";

	static final String THEORETICAL = "theoretical";

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

	private final JdbcTemplate jdbc;

	EvidenceTrail(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	ResumeEvidence.Proof proof(UUID userId, ResumeLine line, String reason) {
		Origin origin = switch (line.kind()) {
			case "job" -> job(userId, line);
			case "project" -> project(userId, line);
			case "knowledge" -> knowledge(userId, line);
			case "school" -> school(userId, line);
			default -> new Origin("Not found in your saved record", UNCONFIRMED, "");
		};
		return new ResumeEvidence.Proof(line.kind(), line.sourceId(), line.label(), line.text(), origin.version(),
				origin.status(), origin.setting(), line.backs(), reason);
	}

	private record Origin(String version, String status, String setting) {
	}

	private Origin job(UUID userId, ResumeLine line) {
		List<Version> versions = jdbc.query("""
				select version_number, body, created_at from source_versions
				where user_id = ? and experience_id = ?
				order by version_number desc
				""", (rs, row) -> new Version(rs.getInt(1), rs.getString(2), "", instant(rs.getTimestamp(3))), userId,
				line.sourceId());
		String quote = norm(line.text());
		for (Version version : versions) {
			if (norm(version.body()).contains(quote)) {
				return new Origin("Job write-up version " + version.number() + ", saved " + DAY.format(version.at()),
						CONFIRMED, "professional");
			}
		}
		if (!versions.isEmpty()) {
			return new Origin("Job record (title or a line edited since version " + versions.getFirst().number() + ")",
					CONFIRMED, "professional");
		}
		return new Origin("Job record", CONFIRMED, "professional");
	}

	private Origin project(UUID userId, ResumeLine line) {
		List<Claim> claims = jdbc.query("""
				select c.status, c.name, c.quote, v.version_number, v.file_name, v.created_at, p.setting
				from evidence_claims c
				join project_source_versions v on v.id = c.source_version_id and v.user_id = c.user_id
				join projects p on p.id = c.project_id and p.user_id = c.user_id
				where c.user_id = ? and c.project_id = ? and c.planned = false
				order by v.version_number desc
				""", (rs, row) -> new Claim(rs.getString(1), rs.getString(2), rs.getString(3),
				new Version(rs.getInt(4), "", rs.getString(5), instant(rs.getTimestamp(6))), rs.getString(7)), userId,
				line.sourceId());
		String quote = norm(line.text());
		List<Claim> holding = new ArrayList<>();
		for (Claim claim : claims) {
			String said = norm(claim.quote().isBlank() ? claim.name() : claim.quote());
			if (!said.isEmpty() && (said.startsWith(quote) || quote.startsWith(said) || norm(claim.name()).equals(quote))) {
				holding.add(claim);
			}
		}
		if (holding.isEmpty()) {
			return new Origin("Project record", UNCONFIRMED, "");
		}
		Claim newest = holding.getFirst();
		String version = "Project file " + newest.version().file() + " version " + newest.version().number() + ", saved "
				+ DAY.format(newest.version().at());
		String status;
		if (holding.stream().anyMatch(claim -> "approved".equals(claim.status()))) {
			status = CONFIRMED;
		}
		else if (holding.stream().allMatch(claim -> "rejected".equals(claim.status()))) {
			status = REJECTED;
		}
		else {
			status = UNCONFIRMED;
		}
		return new Origin(version, status, newest.setting());
	}

	private Origin knowledge(UUID userId, ResumeLine line) {
		List<Origin> rows = jdbc.query("""
				select source_type, status, setting, updated_at from knowledge_entries
				where user_id = ? and id = ?
				""", (rs, row) -> {
			String setting = rs.getString(3) == null ? "" : rs.getString(3);
			String status = switch (rs.getString(2)) {
				case "approved" -> THEORETICAL.equals(setting) ? THEORETICAL : CONFIRMED;
				case "rejected" -> REJECTED;
				default -> UNCONFIRMED;
			};
			return new Origin(label(rs.getString(1)) + " entry, saved " + DAY.format(instant(rs.getTimestamp(4))), status,
					setting);
		}, userId, line.sourceId());
		return rows.isEmpty() ? new Origin("Saved entry not found", UNCONFIRMED, "") : rows.getFirst();
	}

	private Origin school(UUID userId, ResumeLine line) {
		List<Instant> rows = jdbc.query("select updated_at from educations where user_id = ? and id = ?",
				(rs, row) -> instant(rs.getTimestamp(1)), userId, line.sourceId());
		return rows.isEmpty() ? new Origin("Education record not found", UNCONFIRMED, "academic")
				: new Origin("Education record, saved " + DAY.format(rows.getFirst()), CONFIRMED, "academic");
	}

	private static String label(String sourceType) {
		return switch (sourceType) {
			case "interview" -> "Interview answer";
			case "cover_letter" -> "Cover letter";
			case "github_readme" -> "README";
			default -> sourceType.substring(0, 1).toUpperCase(Locale.ROOT) + sourceType.substring(1).replace('_', ' ');
		};
	}

	private static Instant instant(Timestamp timestamp) {
		return timestamp == null ? Instant.EPOCH : timestamp.toInstant();
	}

	private static String norm(String value) {
		return value == null ? "" : value.replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
	}

	private record Version(int number, String body, String file, Instant at) {
	}

	private record Claim(String status, String name, String quote, Version version, String setting) {
	}

}
