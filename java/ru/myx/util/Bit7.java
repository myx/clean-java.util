package ru.myx.util;

import java.util.Arrays;

/** The 7bit transfer encoding: bytes above 127 are replaced by a question mark, and the special
 * characters of RFC 5322 may be quoted with a backslash.
 *
 * @author myx */
public final class Bit7 {

	private static final boolean[] SPECIAL = new boolean[128];

	static {
		for (final char current : "()<>@,;:.[]\"'\\".toCharArray()) {
			Bit7.SPECIAL[current] = true;
		}
	}

	/** Encodes bytes as 7bit text.
	 *
	 * @param input
	 * @param quoteSpecials
	 *            True to put a backslash before each of {@code ()<>@,;:.[]"'\}
	 * @return Encoded bytes. */
	public static final byte[] encode(final byte[] input, final boolean quoteSpecials) {

		if (input == null) {
			throw new java.lang.NullPointerException("7bit encoder - input bytes are null!");
		}
		final byte[] result = new byte[quoteSpecials
			? input.length * 2
			: input.length];
		int target = 0;
		for (final byte current : input) {
			if (current < 0) {
				result[target++] = '?';
				continue;
			}
			if (quoteSpecials && Bit7.SPECIAL[current]) {
				result[target++] = '\\';
			}
			result[target++] = current;
		}
		return target == result.length
			? result
			: Arrays.copyOf(result, target);
	}

	private Bit7() {

		// empty
	}
}
