package com.vettyou.tailor;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExactTokensTest {

	@Test
	void collidingNamesStayDistinct() {
		assertTrue(ExactTokens.contains("Wrote Java services for the clinic schedule.", "Java"));
		assertFalse(ExactTokens.contains("Wrote JavaScript for the clinic schedule.", "Java"));
		assertTrue(ExactTokens.contains("Wrote JavaScript for the clinic schedule.", "JavaScript"));
		assertTrue(ExactTokens.contains("Maintained a C++ controller.", "C++"));
		assertFalse(ExactTokens.contains("Maintained a C++ controller.", "C"));
		assertFalse(ExactTokens.contains("Maintained a C++ controller.", "C#"));
		assertTrue(ExactTokens.contains("Wrote a C# desktop tool.", "C#"));
		assertTrue(ExactTokens.contains("Built a .NET service for the ward.", ".NET"));
		assertFalse(ExactTokens.contains("The node handled the mail.", "Node.js"));
		assertTrue(ExactTokens.contains("The API is Node.js.", "Node.js"));
		assertTrue(ExactTokens.contains("Ran a Kubernetes cluster for the shop.", "Kubernetes"));
		assertFalse(ExactTokens.contains("Built Docker images for the shop.", "Kubernetes"));
		assertTrue(ExactTokens.contains("Built Docker images for the shop.", "Docker"));
		assertFalse(ExactTokens.contains("Ran a Kubernetes cluster for the shop.", "Docker"));
	}

}
