package com.vettyou.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.vettyou.common.InvalidFieldsException;

class TechnologyNamesTest {

	@Test
	void keepsJavaScriptAndCppDistinctFromShorterNames() {
		assertThat(TechnologyNames.from("Shipped a JavaScript UI and a C++ service.", null))
			.containsExactly("JavaScript", "C++");
		assertThat(TechnologyNames.contains("I write JavaScript", "Java")).isFalse();
		assertThat(TechnologyNames.contains("I write C++ and C#", "C")).isFalse();
		assertThat(TechnologyNames.contains("Java on the server", "Java")).isTrue();
	}

	@Test
	void rejectsATechnologyThatIsNotInTheText() {
		assertThatThrownBy(() -> TechnologyNames.from("I write JavaScript.", "Java"))
			.isInstanceOf(InvalidFieldsException.class);
	}

}
