package com.vettyou.tailor;

/** The model JSON failed a check. The same role is asked again. Earlier roles are not repeated. */
class TailorInvalid extends RuntimeException {

	TailorInvalid(String message) {
		super(message);
	}

}
