package com.vettyou.tailor;

/** Earned and possible points for one category. {@code possible} is null when the category is empty (N/A). */
public record Coverage(int supported, int partial, int missing, Double earned, Double possible) {

	public boolean applicable() {
		return possible != null;
	}

}

