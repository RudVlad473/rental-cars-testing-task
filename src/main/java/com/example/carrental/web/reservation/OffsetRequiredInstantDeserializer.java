package com.example.carrental.web.reservation;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * Reads an {@link Instant} only from an ISO-8601 string carrying Z or an offset. Jackson's own
 * deserializer would also take a number, or a numeric string, as seconds since 1970.
 */
public class OffsetRequiredInstantDeserializer extends ValueDeserializer<Instant> {

	@Override
	public Instant deserialize(JsonParser parser, DeserializationContext context) {
		if (!parser.hasToken(JsonToken.VALUE_STRING)) {
			return (Instant) context.handleUnexpectedToken(Instant.class, parser);
		}
		String text = parser.getString();
		try {
			return OffsetDateTime.parse(text).toInstant();
		}
		catch (DateTimeParseException exception) {
			return (Instant) context.handleWeirdStringValue(Instant.class, text,
					"expected an ISO-8601 date-time with Z or an offset");
		}
	}
}
