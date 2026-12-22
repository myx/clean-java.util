package ru.myx.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Quoted-printable (RFC 2045 section 6.7) and the Q encoding of header words (RFC 2047), one
 * operation for each pair of input and output type.
 * <p>
 * Encoding writes lines of at most 76 columns with soft line breaks, turns every line break into
 * CRLF and encodes a lone carriage return. Decoding accepts both cases of hex digits, removes soft
 * line breaks and blanks before a line end, and keeps an invalid escape as it is.
 *
 * @author myx */
public final class QuotedPrintable {

	private static final byte[] BYTES_BASE16 = "0123456789ABCDEF".getBytes(StandardCharsets.US_ASCII);

	private static final int[] XLATDE16 = new int[256];

	private static final boolean[] LITERAL_BODY = new boolean[256];

	private static final boolean[] LITERAL_WORD = new boolean[256];

	static {
		Arrays.fill(QuotedPrintable.XLATDE16, -1);
		for (int i = QuotedPrintable.BYTES_BASE16.length - 1; i >= 0; --i) {
			QuotedPrintable.XLATDE16[QuotedPrintable.BYTES_BASE16[i]] = i;
			QuotedPrintable.XLATDE16[Character.toLowerCase(QuotedPrintable.BYTES_BASE16[i])] = i;
		}
		for (int i = 33; i < 127; ++i) {
			QuotedPrintable.LITERAL_BODY[i] = i != '=';
		}
		for (int i = 0; i < 128; ++i) {
			QuotedPrintable.LITERAL_WORD[i] = Character.isLetterOrDigit(i) || "!*+-/".indexOf(i) != -1;
		}
	}

	/** Encodes input[start..end), which starts at a line start and ends at a line end or at the end
	 * of the input.
	 *
	 * @param input
	 * @param start
	 * @param end
	 * @param result
	 *            Needs room for four bytes for each input byte and eight more.
	 * @return Number of bytes written to the result, from its start. */
	private static final int encodeWindow(final byte[] input, final int start, final int end, final byte[] result) {

		int target = 0;
		int lineLength = 0;
		for (int source = start; source < end; ++source) {
			final int current = input[source] & 0xFF;
			if (current == '\n' || current == '\r' && source + 1 < end && input[source + 1] == '\n') {
				source += current == '\r'
					? 1
					: 0;
				result[target++] = '\r';
				result[target++] = '\n';
				lineLength = 0;
				continue;
			}
			final boolean lineEnd = source + 1 == end || input[source + 1] == '\n' || input[source + 1] == '\r' && source + 2 < end && input[source + 2] == '\n';
			final boolean literal = QuotedPrintable.LITERAL_BODY[current] || (current == ' ' || current == '\t') && !lineEnd;
			if (lineLength + (literal
				? 1
				: 3) > (lineEnd
					? 76
					: 75)) {
				result[target++] = '=';
				result[target++] = '\r';
				result[target++] = '\n';
				lineLength = 0;
			}
			if (literal) {
				result[target++] = (byte) current;
				lineLength++;
			} else {
				result[target++] = '=';
				result[target++] = QuotedPrintable.BYTES_BASE16[current >> 4];
				result[target++] = QuotedPrintable.BYTES_BASE16[current & 15];
				lineLength += 3;
			}
		}
		return target;
	}

	/** Encodes bytes as quoted-printable text.
	 *
	 * @param input
	 * @return Encoded bytes. */
	public static final byte[] encode(final byte[] input) {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable encoder - input bytes are null!");
		}
		final byte[] result = new byte[input.length * 4 + 8];
		return Arrays.copyOf(result, QuotedPrintable.encodeWindow(input, 0, input.length, result));
	}

	/** Encodes a stream in windows that end at a line end, from its start to its end.
	 *
	 * @param input
	 * @param output
	 * @throws IOException
	 *             If reading or writing fails. */
	public static final void encode(final InputStream input, final OutputStream output) throws IOException {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable encoder - input stream is null!");
		}
		byte[] chunk = new byte[512];
		byte[] window = new byte[chunk.length * 4 + 8];
		int filled = 0;
		while (true) {
			if (filled == chunk.length) {
				chunk = Arrays.copyOf(chunk, chunk.length * 2);
				window = new byte[chunk.length * 4 + 8];
			}
			final int from = filled;
			final int space = chunk.length - filled;
			final int read = input.read(chunk, filled, space);
			int end = filled;
			if (read != -1) {
				filled += read;
				end = filled;
				while (end > from && chunk[end - 1] != '\n') {
					--end;
				}
				if (end == from) {
					continue;
				}
			}
			output.write(window, 0, QuotedPrintable.encodeWindow(chunk, 0, end, window));
			if (read == -1) {
				return;
			}
			System.arraycopy(chunk, end, chunk, 0, filled - end);
			filled -= end;
			if (read == space && chunk.length < 8192) {
				chunk = Arrays.copyOf(chunk, chunk.length * 2);
				window = new byte[chunk.length * 4 + 8];
			}
		}
	}

	/** Decodes input[start..end), which starts at a line start and ends at a line end or at the end
	 * of the input.
	 *
	 * @param input
	 * @param start
	 * @param end
	 * @param result
	 * @param resultStart
	 * @return Position in the result after the last byte written. */
	private static final int decodeWindow(final byte[] input, final int start, final int end, final byte[] result, final int resultStart) {

		int target = resultStart;
		int source = start;
		while (source < end) {
			final byte current = input[source];
			if (current == '=') {
				final int high = source + 1 < end
					? QuotedPrintable.XLATDE16[input[source + 1] & 0xFF]
					: -1;
				final int low = high >= 0 && source + 2 < end
					? QuotedPrintable.XLATDE16[input[source + 2] & 0xFF]
					: -1;
				if (low >= 0) {
					result[target++] = (byte) (high << 4 | low);
					source += 3;
				} else if (source + 2 < end && input[source + 1] == '\r' && input[source + 2] == '\n') {
					source += 3;
				} else if (source + 1 < end && input[source + 1] == '\n') {
					source += 2;
				} else if (source + 1 == end) {
					source++;
				} else {
					result[target++] = '=';
					source++;
				}
			} else if (current == ' ' || current == '\t') {
				int run = source;
				while (run < end && (input[run] == ' ' || input[run] == '\t')) {
					run++;
				}
				if (run < end && input[run] != '\r' && input[run] != '\n') {
					System.arraycopy(input, source, result, target, run - source);
					target += run - source;
				}
				source = run;
			} else {
				result[target++] = current;
				source++;
			}
		}
		return target;
	}

	/** Decodes quoted-printable bytes.
	 *
	 * @param input
	 * @return Decoded bytes. */
	public static final byte[] decode(final byte[] input) {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable decoder - input bytes are null!");
		}
		final byte[] result = new byte[input.length];
		return Arrays.copyOf(result, QuotedPrintable.decodeWindow(input, 0, input.length, result, 0));
	}

	/** Decodes a stream in windows that end at a line end, from its start to its end.
	 *
	 * @param input
	 * @param output
	 * @throws IOException
	 *             If reading or writing fails. */
	public static final void decode(final InputStream input, final OutputStream output) throws IOException {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable decoder - input stream is null!");
		}
		byte[] chunk = new byte[512];
		byte[] window = new byte[chunk.length];
		int filled = 0;
		while (true) {
			if (filled == chunk.length) {
				chunk = Arrays.copyOf(chunk, chunk.length * 2);
				window = new byte[chunk.length];
			}
			final int from = filled;
			final int space = chunk.length - filled;
			final int read = input.read(chunk, filled, space);
			int end = filled;
			if (read != -1) {
				filled += read;
				end = filled;
				while (end > from && chunk[end - 1] != '\n') {
					--end;
				}
				if (end == from) {
					continue;
				}
			}
			output.write(window, 0, QuotedPrintable.decodeWindow(chunk, 0, end, window, 0));
			if (read == -1) {
				return;
			}
			System.arraycopy(chunk, end, chunk, 0, filled - end);
			filled -= end;
			if (read == space && chunk.length < 8192) {
				chunk = Arrays.copyOf(chunk, chunk.length * 2);
				window = new byte[chunk.length];
			}
		}
	}

	/** Encodes input[start..end) as the text of a header word: letters, digits and the characters
	 * !*+-/ stay, a blank becomes an underscore, any other byte becomes an escape.
	 *
	 * @param input
	 * @param start
	 * @param end
	 * @return Encoded bytes. */
	public static final byte[] encodeQ(final byte[] input, final int start, final int end) {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable q encoder - input bytes are null!");
		}
		final byte[] result = new byte[(end - start) * 3];
		int target = 0;
		for (int source = start; source < end; ++source) {
			final int current = input[source] & 0xFF;
			if (QuotedPrintable.LITERAL_WORD[current]) {
				result[target++] = (byte) current;
			} else if (current == ' ') {
				result[target++] = '_';
			} else {
				result[target++] = '=';
				result[target++] = QuotedPrintable.BYTES_BASE16[current >> 4];
				result[target++] = QuotedPrintable.BYTES_BASE16[current & 15];
			}
		}
		return Arrays.copyOf(result, target);
	}

	/** Decodes input[start..end) as the text of a header word, with no escape cut at the end.
	 *
	 * @param input
	 * @param start
	 * @param end
	 * @param result
	 * @param resultStart
	 * @return Position in the result after the last byte written. */
	private static final int decodeQWindow(final byte[] input, final int start, final int end, final byte[] result, final int resultStart) {

		int target = resultStart;
		for (int source = start; source < end; ++source) {
			final byte current = input[source];
			final int high = current == '=' && source + 2 < end
				? QuotedPrintable.XLATDE16[input[source + 1] & 0xFF]
				: -1;
			final int low = high >= 0
				? QuotedPrintable.XLATDE16[input[source + 2] & 0xFF]
				: -1;
			if (low >= 0) {
				result[target++] = (byte) (high << 4 | low);
				source += 2;
			} else if (current == '_') {
				result[target++] = ' ';
			} else if (current != '\r' && current != '\n') {
				result[target++] = current;
			}
		}
		return target;
	}

	/** Decodes the text of a header word: an underscore becomes a blank, escapes become bytes and
	 * line breaks are dropped.
	 *
	 * @param input
	 * @return Decoded bytes. */
	public static final byte[] decodeQ(final byte[] input) {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable q decoder - input bytes are null!");
		}
		final byte[] result = new byte[input.length];
		return Arrays.copyOf(result, QuotedPrintable.decodeQWindow(input, 0, input.length, result, 0));
	}

	/** Decodes the text of a header word from a stream in small windows, from its start to its end.
	 *
	 * @param input
	 * @param output
	 * @throws IOException
	 *             If reading or writing fails. */
	public static final void decodeQ(final InputStream input, final OutputStream output) throws IOException {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable q decoder - input stream is null!");
		}
		byte[] chunk = new byte[512];
		byte[] window = new byte[chunk.length];
		int filled = 0;
		while (true) {
			final int space = chunk.length - filled;
			final int read = input.read(chunk, filled, space);
			int end = filled;
			if (read != -1) {
				filled += read;
				end = filled;
				if (chunk[filled - 1] == '=') {
					end = filled - 1;
				} else if (filled > 1 && chunk[filled - 2] == '=') {
					end = filled - 2;
				}
			}
			output.write(window, 0, QuotedPrintable.decodeQWindow(chunk, 0, end, window, 0));
			if (read == -1) {
				return;
			}
			System.arraycopy(chunk, end, chunk, 0, filled - end);
			filled -= end;
			if (read == space && chunk.length < 8192) {
				chunk = Arrays.copyOf(chunk, chunk.length * 2);
				window = new byte[chunk.length];
			}
		}
	}

	/** Decodes the text of a header word given as a String, as {@link #decodeQ(byte[])} does.
	 *
	 * @param input
	 * @return Decoded bytes. */
	public static final byte[] decodeQ(final String input) {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable q decoder - input string is null!");
		}
		final byte[] result = new byte[input.length()];
		int target = 0;
		for (int source = 0; source < result.length; ++source) {
			final char current = input.charAt(source);
			final int high = current == '=' && source + 2 < result.length && input.charAt(source + 1) < 256
				? QuotedPrintable.XLATDE16[input.charAt(source + 1)]
				: -1;
			final int low = high >= 0 && input.charAt(source + 2) < 256
				? QuotedPrintable.XLATDE16[input.charAt(source + 2)]
				: -1;
			if (low >= 0) {
				result[target++] = (byte) (high << 4 | low);
				source += 2;
			} else if (current == '_') {
				result[target++] = ' ';
			} else if (current != '\r' && current != '\n') {
				result[target++] = (byte) current;
			}
		}
		return Arrays.copyOf(result, target);
	}

	/** Length of the Q encoding of text, taking each char as one byte.
	 *
	 * @param input
	 * @return Number of bytes. */
	public static final int encodedLength(final char[] input) {

		if (input == null) {
			throw new java.lang.NullPointerException("quoted-printable q length - input chars are null!");
		}
		int result = 0;
		for (final char current : input) {
			result += QuotedPrintable.LITERAL_WORD[current & 0xFF] || current == ' '
				? 1
				: 3;
		}
		return result;
	}

	private QuotedPrintable() {

		// empty
	}
}
