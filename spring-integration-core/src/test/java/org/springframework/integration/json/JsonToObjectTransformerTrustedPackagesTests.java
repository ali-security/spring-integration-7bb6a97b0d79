/*
 * Copyright 2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.integration.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;
import java.util.Map;
import java.util.logging.Level;

import org.junit.jupiter.api.Test;

import org.springframework.core.ResolvableType;
import org.springframework.integration.mapping.support.JsonHeaders;
import org.springframework.integration.support.MessageBuilder;
import org.springframework.integration.transformer.MessageTransformationException;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.GenericMessage;

/**
 * Tests for the trusted packages restriction applied to the target type resolved from the
 * {@link JsonHeaders} type id headers of an (untrusted) request message.
 */
class JsonToObjectTransformerTrustedPackagesTests {

	@Test
	void typeIdHeaderFromUntrustedPackageIsRejected() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("{\"name\":\"John\"}")
						.setHeader(JsonHeaders.TYPE_ID, UntrustedPojo.class.getName())
						.build();

		assertRejected(transformer, message, UntrustedPojo.class);
	}

	@Test
	void typeIdHeaderAsClassFromUntrustedPackageIsRejected() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("{\"name\":\"John\"}")
						.setHeader(JsonHeaders.TYPE_ID, UntrustedPojo.class)
						.build();

		assertRejected(transformer, message, UntrustedPojo.class);
	}

	@Test
	void contentTypeIdHeaderFromUntrustedPackageIsRejected() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("[{\"name\":\"John\"}]")
						.setHeader(JsonHeaders.TYPE_ID, "java.util.ArrayList")
						.setHeader(JsonHeaders.CONTENT_TYPE_ID, UntrustedPojo.class.getName())
						.build();

		assertRejected(transformer, message, UntrustedPojo.class);
	}

	@Test
	void mapValueContentTypeIdHeaderFromUntrustedPackageIsRejected() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("{\"key\":{\"name\":\"John\"}}")
						.setHeader(JsonHeaders.TYPE_ID, "java.util.HashMap")
						.setHeader(JsonHeaders.KEY_TYPE_ID, "java.lang.String")
						.setHeader(JsonHeaders.CONTENT_TYPE_ID, UntrustedPojo.class.getName())
						.build();

		assertRejected(transformer, message, UntrustedPojo.class);
	}

	@Test
	void keyTypeIdHeaderFromUntrustedPackageIsRejected() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("{\"key\":\"value\"}")
						.setHeader(JsonHeaders.TYPE_ID, "java.util.HashMap")
						.setHeader(JsonHeaders.KEY_TYPE_ID, UntrustedPojo.class.getName())
						.setHeader(JsonHeaders.CONTENT_TYPE_ID, "java.lang.String")
						.build();

		assertRejected(transformer, message, UntrustedPojo.class);
	}

	@Test
	void resolvableTypeHeaderFromUntrustedPackageIsRejected() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("[{\"name\":\"John\"}]")
						.setHeader(JsonHeaders.RESOLVABLE_TYPE,
								ResolvableType.forClassWithGenerics(List.class, UntrustedPojo.class))
						.build();

		assertRejected(transformer, message, UntrustedPojo.class);
	}

	@Test
	void typeIdHeaderFromJavaUtilLoggingIsRejected() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("\"INFO\"")
						.setHeader(JsonHeaders.TYPE_ID, "java.util.logging.Level")
						.build();

		assertRejected(transformer, message, Level.class);
	}

	@Test
	void typeIdHeadersFromDefaultTrustedPackagesAreAccepted() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("{\"key\":[\"value\"]}")
						.setHeader(JsonHeaders.TYPE_ID, "java.util.LinkedHashMap")
						.setHeader(JsonHeaders.KEY_TYPE_ID, "java.lang.String")
						.setHeader(JsonHeaders.CONTENT_TYPE_ID, "java.util.ArrayList")
						.build();

		Message<?> result = transformer.transform(message);

		assertThat(result.getPayload()).isInstanceOf(Map.class);
		assertThat(((Map<?, ?>) result.getPayload()).get("key")).isInstanceOf(List.class);
		assertThat(result.getHeaders().containsKey(JsonHeaders.TYPE_ID)).isFalse();
		assertThat(result.getHeaders().containsKey(JsonHeaders.KEY_TYPE_ID)).isFalse();
		assertThat(result.getHeaders().containsKey(JsonHeaders.CONTENT_TYPE_ID)).isFalse();
	}

	@Test
	void typeIdHeaderWithSelfReferencingTypeVariableDoesNotOverflow() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		Message<?> message =
				MessageBuilder.withPayload("\"FOO\"")
						.setHeader(JsonHeaders.TYPE_ID, "java.lang.Enum")
						.build();

		assertThatExceptionOfType(MessageTransformationException.class)
				.isThrownBy(() -> transformer.transform(message))
				.satisfies((ex) ->
						assertThat(ex.getCause().getMessage()).doesNotContain("is not in the trusted packages"));
	}

	@Test
	void typeIdHeaderIsAcceptedWhenItsPackageIsTrusted() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		transformer.setTrustedPackages(getClass().getPackage().getName());
		Message<?> message =
				MessageBuilder.withPayload("{\"name\":\"John\"}")
						.setHeader(JsonHeaders.TYPE_ID, UntrustedPojo.class.getName())
						.build();

		Message<?> result = transformer.transform(message);

		assertThat(result.getPayload())
				.isInstanceOfSatisfying(UntrustedPojo.class,
						(pojo) -> assertThat(pojo.getName()).isEqualTo("John"));
	}

	@Test
	void typeIdHeaderIsAcceptedWhenAllPackagesAreTrusted() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		transformer.setTrustedPackages("*");
		Message<?> message =
				MessageBuilder.withPayload("[{\"name\":\"John\"}]")
						.setHeader(JsonHeaders.TYPE_ID, "java.util.ArrayList")
						.setHeader(JsonHeaders.CONTENT_TYPE_ID, UntrustedPojo.class.getName())
						.build();

		Message<?> result = transformer.transform(message);

		assertThat(result.getPayload()).isInstanceOf(List.class);
		assertThat(((List<?>) result.getPayload()).get(0))
				.isInstanceOfSatisfying(UntrustedPojo.class,
						(pojo) -> assertThat(pojo.getName()).isEqualTo("John"));
	}

	@Test
	void explicitlyConfiguredTargetTypeIsNotRestricted() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer(UntrustedPojo.class);
		Message<?> result = transformer.transform(new GenericMessage<>("{\"name\":\"John\"}"));

		assertThat(result.getPayload())
				.isInstanceOfSatisfying(UntrustedPojo.class,
						(pojo) -> assertThat(pojo.getName()).isEqualTo("John"));
	}

	private static void assertRejected(JsonToObjectTransformer transformer, Message<?> message,
			Class<?> rejectedClass) {

		assertThatExceptionOfType(MessageTransformationException.class)
				.isThrownBy(() -> transformer.transform(message))
				.withCauseInstanceOf(IllegalArgumentException.class)
				.satisfies((ex) ->
						assertThat(ex.getCause())
								.hasMessageContaining("is not in the trusted packages")
								.hasMessageContaining(rejectedClass.getName()));
	}

	/**
	 * A POJO whose package ({@code org.springframework.integration.json}) is not part of the
	 * default trusted packages, standing in for an attacker-chosen deserialization target.
	 */
	public static class UntrustedPojo {

		private String name;

		public String getName() {
			return this.name;
		}

		public void setName(String name) {
			this.name = name;
		}

	}

}
