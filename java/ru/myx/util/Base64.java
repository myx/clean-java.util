/*
 * Created on 12.03.2006
 *
 * moved from ae3.api/ru.myx.ae3.help package @ 20211105
 */
package ru.myx.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.io.UnsupportedEncodingException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Base64 (RFC 4648) with MIME line breaks (RFC 2045), one operation for each pair of input and
 * output type.
 * <p>
 * Decoding is lenient: characters outside the alphabet, line breaks and blanks included, are
 * skipped, the padding character ends the data and a damaged tail is decoded as far as it goes.
 * Encoding to a byte array or a String with the same output as the JDK is obsolete, see the
 * deprecated methods.
 *
 * @author myx */
public final class Base64 {
	
	private static final byte[] SYMBOLS_BYTES = new byte[64];
	
	private static final byte[] VALUES_BYTES = new byte[256];
	
	private static final int CHUNK_LINES = 57 * 144;
	
	private static final short[] PAIRS_SHORT = new short[4096];
	
	private static final int[] PAIRS_INT = new int[4096];
	
	private static final VarHandle READ_LONG = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.BIG_ENDIAN);
	
	private static final VarHandle WRITE_LONG = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);
	
	private static final VarHandle WRITE_SHORT = MethodHandles.byteArrayViewVarHandle(short[].class, ByteOrder.LITTLE_ENDIAN);
	
	// base 64 byte decoding mapping
	private static final byte[] bytes = new byte[256];
	
	// base 64 character encoding mapping
	private static final char[] code = {
			'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J', 'K', 'L', 'M', 'N', 'O', 'P', 'Q', 'R', 'S', 'T', 'U', 'V', 'W', 'X', 'Y', 'Z', 'a', 'b', 'c', 'd', 'e', 'f', 'g',
			'h', 'i', 'j', 'k', 'l', 'm', 'n', 'o', 'p', 'q', 'r', 's', 't', 'u', 'v', 'w', 'x', 'y', 'z', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '+', '/'
	};
	static {
		// characters mapped to their byte value
		for (int i = Base64.code.length - 1; i >= 0; --i) {
			Base64.bytes[Base64.code[i]] = (byte) i;
		}
		Arrays.fill(Base64.VALUES_BYTES, (byte) -1);
		for (int i = Base64.code.length - 1; i >= 0; --i) {
			Base64.SYMBOLS_BYTES[i] = (byte) Base64.code[i];
			Base64.VALUES_BYTES[Base64.code[i]] = (byte) i;
		}
		for (int i = 0; i < 4096; ++i) {
			Base64.PAIRS_SHORT[i] = (short) (Base64.SYMBOLS_BYTES[i >> 6] & 0xFF | (Base64.SYMBOLS_BYTES[i & 63] & 0xFF) << 8);
			Base64.PAIRS_INT[i] = Base64.PAIRS_SHORT[i] & 0xFFFF;
		}
	}
	
	/** Decode a base64 encoded char array.
	 *
	 * @param ch
	 *            Char array to decode
	 * @param lines
	 * @return A byte array of the decoded file
	 * @throws UnsupportedEncodingException
	 *             If the input file is not properly encoded */
	private static final byte[] decodeIntern(final char[] ch, final boolean lines) throws UnsupportedEncodingException {
		
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		// base64 is made up in 4 byte chunks, so get a buffer to
		// store each encoded part in
		final char[] buff = new char[4];
		int count = 0; // keep track of the file length
		if (lines) {
			while (count < ch.length) {
				for (int j = 0; j < buff.length; j++) {
					char chr;
					do {
						// if file is not dividable by four it is not
						// properly
						// encoded so throw an exception
						if (count >= ch.length) {
							throw new UnsupportedEncodingException("Invalid base64 encoding.");
						}
						chr = ch[count];
						count++;
					} while (chr == '\n' || chr == '\r' || chr == ' '); // loop
					// to
					// avoid
					// CRLF's
					buff[j] = chr;
				}
				Base64.doDecode(buff, out); // decode buffer to
				// outputstream
			}
		} else {
			while (count < ch.length) {
				for (int j = 0; j < buff.length; j++) {
					char chr;
					do {
						// if file is not dividable by four it is not
						// properly
						// encoded so throw an exception
						if (count >= ch.length) {
							throw new UnsupportedEncodingException("Invalid base64 encoding.");
						}
						chr = ch[count];
						count++;
					} while (chr == '\n' || chr == '\r'); // loop
					// to
					// avoid
					// CRLF's
					buff[j] = chr == ' '
						? '+'
						: chr;
				}
				Base64.doDecode(buff, out); // decode buffer to
				// outputstream
			}
		}
		return out.toByteArray();
	}
	
	private static final void doDecode(final char[] org, final ByteArrayOutputStream out) {
		
		// the first two characters are always present so get their
		// byte representation
		final byte b_1 = Base64.bytes[org[0] & 0xff];
		final byte b_2 = Base64.bytes[org[1] & 0xff];
		// encode the first byte
		out.write((byte) (b_1 << 2 & 0xfc | b_2 >>> 4 & 3));
		// character 3 and 4 can be '=' characters to mark the end of the
		// file,
		// but if they are not - encode them too
		if (org[2] != '=') {
			final byte b_3 = Base64.bytes[org[2] & 0xff];
			out.write((byte) (b_2 << 4 & 0xf0 | b_3 >>> 2 & 0xf));
			if (org[3] != '=') {
				final byte b_4 = Base64.bytes[org[3] & 0xff];
				out.write((byte) (b_3 << 6 & 0xc0 | b_4 & 0x3f));
			}
		}
	}
	
	private static final void doEncode(final byte[] org, final int len, final StringWriter sw) {
		
		// even if there is only one byte to encode, it will be
		// represented by two characters
		sw.write(Base64.code[org[0] >>> 2 & 0x3f]);
		sw.write(Base64.code[org[0] << 4 & 0x30 | org[1] >>> 4 & 0x0f]);
		// then switch through the number of characters to encode and
		// fill with '=' characters if we're at the end of the file
		switch (len) {
			case 3 :
				sw.write(Base64.code[org[1] << 2 & 0x3c | org[2] >>> 6 & 0x03]);
				sw.write(Base64.code[org[2] & 0x3f]);
				break;
			case 2 :
				sw.write(Base64.code[org[1] << 2 & 0x3c | org[2] >>> 6 & 0x03]);
				sw.write('=');
				break;
			case 1 :
				sw.write('=');
				sw.write('=');
				break;
			default :
		}
	}
	
	// do the decoding
	/** Encode byte array to a base64 encoded String.
	 *
	 * @param b
	 *            Byte array to encode.
	 * @param lines
	 * @return A string representation of the encoded file. */
	private static final String encodeIntern(final byte[] b, final boolean lines) {
		
		final StringWriter sw = new StringWriter();
		int i = 0; // file length count
		int linecount = 0; // line width count
		// encoding is made by dividing 3 bytes into 4
		// 6 bits representations, so get a buffer
		final byte[] tmp = new byte[3];
		while (i < b.length) {
			// decide if we have reached the end of the file
			// and set "len" value to the appropriate length
			// and read bytes into buffer
			int len = 0;
			if (i + 2 < b.length) {
				for (int j = 0; j < 3; j++) {
					tmp[j] = b[i];
					++i;
				}
				len = 3;
			} else //
			if (i + 1 < b.length) {
				for (int j = 0; j < 2; j++) {
					tmp[j] = b[i];
					++i;
				}
				tmp[2] = 0x00;
				len = 2;
			} else {
				tmp[0] = b[i];
				tmp[1] = 0x00;
				tmp[2] = 0x00;
				len = 1;
				++i;
			}
			// line width in base64 should not extend 76 characters
			// so if it does...
			if (lines && linecount + 4 > 76) {
				sw.write("\r\n");
				linecount = 0;
			}
			// "len" is set to the number of bytes in the buffer to encode
			Base64.doEncode(tmp, len, sw);
			linecount += 4;
		}
		return sw.toString();
	}
	
	/** Encodes input[start..end) as MIME lines of 76 columns.
	 *
	 * @param input
	 * @param start
	 * @param end
	 *            Start of a line, or the end of the input.
	 * @param output
	 * @param breakFirst
	 *            Write a line break before the first line.
	 * @return Number of bytes written to the output, from its start. */
	private static final int encodeLinesWindow(final byte[] input, final int start, final int end, final byte[] output, final boolean breakFirst) {
		
		final int[] pairs = Base64.PAIRS_INT;
		int target = 0;
		int line = start;
		for (; line + 65 <= end; line += 57) {
			if (line > start || breakFirst) {
				output[target++] = '\r';
				output[target++] = '\n';
			}
			int source = line;
			for (int step = 0; step < 9; ++step, source += 6, target += 8) {
				final long bits = (long) Base64.READ_LONG.get(input, source) >>> 16;
				Base64.WRITE_LONG.set(
						output,
						target,
						pairs[(int) (bits >>> 36) & 4095] | (long) pairs[(int) (bits >>> 24) & 4095] << 16 | (long) pairs[(int) (bits >>> 12) & 4095] << 32
								| (long) pairs[(int) bits & 4095] << 48);
			}
			final int bits = (input[source] & 0xFF) << 16 | (input[source + 1] & 0xFF) << 8 | input[source + 2] & 0xFF;
			Base64.WRITE_SHORT.set(output, target, Base64.PAIRS_SHORT[bits >> 12]);
			Base64.WRITE_SHORT.set(output, target + 2, Base64.PAIRS_SHORT[bits & 4095]);
			target += 4;
		}
		for (; line < end; line += 57) {
			if (line > start || breakFirst) {
				output[target++] = '\r';
				output[target++] = '\n';
			}
			target = Base64.encodeBlock(input, line, Math.min(line + 57, end), output, target);
		}
		return target;
	}
	
	/** Decodes base64 bytes the same way as {@link #decode(String)}, into one array of the exact
	 * size.
	 *
	 * @param input
	 * @return Decoded bytes. */
	public static final byte[] decode(final byte[] input) {
		
		if (input == null) {
			throw new java.lang.NullPointerException("base64 decoder - input bytes are null!");
		}
		final byte[] values = Base64.VALUES_BYTES;
		final int length = input.length;
		int valid = 0;
		for (int index = 0; index < length; ++index) {
			if (values[input[index] & 0xFF] >= 0) {
				++valid;
			} else if (input[index] == '=') {
				break;
			}
		}
		final byte[] result = new byte[valid / 4 * 3 + (valid & 3) * 3 / 4];
		int target = 0;
		int source = 0;
		while (true) {
			while (source + 4 <= length) {
				final int v0 = values[input[source] & 0xFF];
				final int v1 = values[input[source + 1] & 0xFF];
				final int v2 = values[input[source + 2] & 0xFF];
				final int v3 = values[input[source + 3] & 0xFF];
				if ((v0 | v1 | v2 | v3) < 0) {
					break;
				}
				final int bits = v0 << 18 | v1 << 12 | v2 << 6 | v3;
				result[target++] = (byte) (bits >> 16);
				result[target++] = (byte) (bits >> 8);
				result[target++] = (byte) bits;
				source += 4;
			}
			int bits = 0;
			int count = 0;
			for (; source < length && count < 4; ++source) {
				final byte current = input[source];
				final int value = values[current & 0xFF];
				if (value < 0) {
					if (current == '=') {
						source = length;
						break;
					}
					continue;
				}
				bits = bits << 6 | value;
				++count;
			}
			if (count == 4) {
				result[target++] = (byte) (bits >> 16);
				result[target++] = (byte) (bits >> 8);
				result[target++] = (byte) bits;
				continue;
			}
			if (count == 3) {
				result[target++] = (byte) (bits >> 10);
				result[target++] = (byte) (bits >> 2);
			} else if (count == 2) {
				result[target++] = (byte) (bits >> 4);
			}
			break;
		}
		return result;
	}
	
	/** Decodes a base64 stream in small windows, from its start to its end, holding no more than
	 * one window and the state of one group.
	 *
	 * @param input
	 * @param output
	 * @throws IOException
	 *             If reading or writing fails. */
	public static final void decode(final InputStream input, final OutputStream output) throws IOException {
		
		if (input == null) {
			throw new java.lang.NullPointerException("base64 decoder - input stream is null!");
		}
		byte[] chunk = new byte[512];
		byte[] result = new byte[chunk.length / 4 * 3 + 8];
		int state = 0;
		for (int read = input.read(chunk); read != -1; read = input.read(chunk)) {
			final long block = Base64.decodeBlock(chunk, 0, read, result, 0, state, false);
			output.write(result, 0, (int) block);
			state = (int) (block >>> 32);
			if (read == chunk.length && chunk.length < 8192) {
				chunk = new byte[chunk.length * 2];
				result = new byte[chunk.length / 4 * 3 + 8];
			}
		}
		output.write(result, 0, (int) Base64.decodeBlock(chunk, 0, 0, result, 0, state, true));
	}
	
	/** Decodes a base64 string, skipping characters outside the alphabet and stopping at the
	 * padding.
	 *
	 * @param input
	 * @return Decoded bytes. */
	public static final byte[] decode(final String input) {
		
		if (input == null) {
			throw new java.lang.NullPointerException("base64 decoder - input string is null!");
		}
		final byte[] values = Base64.VALUES_BYTES;
		final int length = input.length();
		final byte[] result = new byte[length / 4 * 3 + 3];
		final char[] chunk = new char[Math.min(length, 4096)];
		int target = 0;
		int bits = 0;
		int count = 0;
		for (int offset = 0; offset < length; offset += chunk.length) {
			final int read = Math.min(chunk.length, length - offset);
			input.getChars(offset, offset + read, chunk, 0);
			int source = 0;
			while (source < read) {
				if (count == 0) {
					while (source + 4 <= read) {
						final char c0 = chunk[source];
						final char c1 = chunk[source + 1];
						final char c2 = chunk[source + 2];
						final char c3 = chunk[source + 3];
						if ((c0 | c1 | c2 | c3) > 255) {
							break;
						}
						final int v0 = values[c0];
						final int v1 = values[c1];
						final int v2 = values[c2];
						final int v3 = values[c3];
						if ((v0 | v1 | v2 | v3) < 0) {
							break;
						}
						final int quad = v0 << 18 | v1 << 12 | v2 << 6 | v3;
						result[target++] = (byte) (quad >> 16);
						result[target++] = (byte) (quad >> 8);
						result[target++] = (byte) quad;
						source += 4;
					}
					if (source >= read) {
						break;
					}
				}
				final char current = chunk[source++];
				final int value = current < 256
					? values[current]
					: -1;
				if (value < 0) {
					if (current == '=') {
						offset = length;
						break;
					}
					continue;
				}
				bits = bits << 6 | value;
				if (++count == 4) {
					result[target++] = (byte) (bits >> 16);
					result[target++] = (byte) (bits >> 8);
					result[target++] = (byte) bits;
					bits = 0;
					count = 0;
				}
			}
		}
		if (count == 3) {
			result[target++] = (byte) (bits >> 10);
			result[target++] = (byte) (bits >> 2);
		} else if (count == 2) {
			result[target++] = (byte) (bits >> 4);
		}
		return Arrays.copyOf(result, target);
	}
	
	/** Convert BASE64 encoded string to a byte array.
	 *
	 * @param string
	 * @param lines
	 * @return bytes */
	public static final byte[] decode(final String string, final boolean lines) {
		
		try {
			return Base64.decodeIntern(string.toCharArray(), lines);
		} catch (final UnsupportedEncodingException e) {
			throw new RuntimeException("Decoder error: " + e.getMessage(), e);
		}
	}
	
	/** Decodes input[start..end) into the output from outputStart. What is left of a group of four
	 * characters is kept in the state between calls, so the input may be cut anywhere. The output
	 * needs room for (end - start) / 4 * 3 + 8 bytes.
	 *
	 * @param input
	 * @param start
	 * @param end
	 * @param output
	 * @param outputStart
	 * @param state
	 *            Zero for the first call, then the state returned by the previous call.
	 * @param last
	 *            True for the final call: writes the bytes of a partial last group.
	 * @return The number of bytes written in the lower 32 bits, the new state in the upper 32
	 *         bits. */
	public static final long decodeBlock(final byte[] input, final int start, final int end, final byte[] output, final int outputStart, final int state, final boolean last) {
		
		final byte[] values = Base64.VALUES_BYTES;
		int bits = state & 0x3FFFF;
		int count = state >> 18 & 3;
		boolean done = (state >> 20 & 1) != 0;
		int target = outputStart;
		int source = start;
		while (!done && source < end) {
			if (count == 0) {
				while (source + 4 <= end) {
					final int v0 = values[input[source] & 0xFF];
					final int v1 = values[input[source + 1] & 0xFF];
					final int v2 = values[input[source + 2] & 0xFF];
					final int v3 = values[input[source + 3] & 0xFF];
					if ((v0 | v1 | v2 | v3) < 0) {
						break;
					}
					final int quad = v0 << 18 | v1 << 12 | v2 << 6 | v3;
					output[target++] = (byte) (quad >> 16);
					output[target++] = (byte) (quad >> 8);
					output[target++] = (byte) quad;
					source += 4;
				}
				if (source >= end) {
					break;
				}
			}
			final byte current = input[source++];
			final int value = values[current & 0xFF];
			if (value < 0) {
				done = current == '=';
				continue;
			}
			bits = bits << 6 | value;
			if (++count == 4) {
				output[target++] = (byte) (bits >> 16);
				output[target++] = (byte) (bits >> 8);
				output[target++] = (byte) bits;
				bits = 0;
				count = 0;
			}
		}
		if (last) {
			if (count == 3) {
				output[target++] = (byte) (bits >> 10);
				output[target++] = (byte) (bits >> 2);
			} else if (count == 2) {
				output[target++] = (byte) (bits >> 4);
			}
			bits = 0;
			count = 0;
		}
		return target - outputStart | (long) (bits | count << 18 | (done
			? 1 << 20
			: 0)) << 32;
	}
	
	/** Obsolete: use the JDK encoder, it gives the same output, is faster and allocates the same.
	 * <p>
	 * Same output as {@code java.util.Base64.getEncoder().encodeToString(bytes)}. Where the result
	 * is written out as bytes, use {@code java.util.Base64.getEncoder().encode(bytes)} instead: it
	 * skips the String copy and allocates half as much. The JDK encoder is stateless and safe for
	 * any number of threads, keep it in a static final field.
	 *
	 * <pre>
	 *
	 * private static final java.util.Base64.Encoder BASE64 = java.util.Base64.getEncoder();
	 *
	 * final String token = BASE64.encodeToString(("\0" + user + "\0" + password).getBytes(StandardCharsets.UTF_8));
	 * </pre>
	 *
	 * @param bytes
	 * @return string
	 * @deprecated use {@code java.util.Base64.getEncoder().encodeToString(bytes)} */
	@Deprecated
	public static final String encode(final byte[] bytes) {
		
		if (bytes == null) {
			throw new java.lang.NullPointerException("base64 encoder - input bytes are null!");
		}
		return java.util.Base64.getEncoder().encodeToString(bytes);
		/** old code: <code>
		final byte[] output = new byte[(bytes.length + 2) / 3 * 4];
		Base64.encodeBlock(bytes, 0, bytes.length, output, 0);
		return new String(output, StandardCharsets.ISO_8859_1);
		 * </code> */
	}
	
	/** Convert byte array to a BASE64 encoded string.
	 *
	 * @param bytes
	 * @param lines
	 * @return string */
	public static final String encode(final byte[] bytes, final boolean lines) {
		
		if (bytes == null) {
			throw new java.lang.NullPointerException("base64 encoder - input bytes are null!");
		}
		return Base64.encodeIntern(bytes, lines);
	}
	
	/** Encodes a stream in small windows, from its start to its end, holding no more than one
	 * window.
	 *
	 * @param input
	 * @param output
	 * @param lines
	 *            True for MIME lines of 76 columns, CRLF between them and none after the last,
	 *            false for one unbroken line.
	 * @throws IOException
	 *             If reading or writing fails. */
	public static final void encode(final InputStream input, final OutputStream output, final boolean lines) throws IOException {
		
		if (input == null) {
			throw new java.lang.NullPointerException("base64 encoder - input stream is null!");
		}
		final int limit = lines
			? Base64.CHUNK_LINES
			: 3 * 2736;
		int chunk = lines
			? 57 * 8
			: 3 * 128;
		byte[] source = new byte[chunk];
		byte[] window = new byte[(chunk + 2) / 3 * 4 + chunk / 57 * 2 + 8];
		boolean breakFirst = false;
		for (boolean last = false; !last;) {
			int read = 0;
			while (read < source.length) {
				final int count = input.read(source, read, source.length - read);
				if (count == -1) {
					last = true;
					break;
				}
				read += count;
			}
			if (read > 0) {
				output.write(
						window,
						0,
						lines
							? Base64.encodeLinesWindow(source, 0, read, window, breakFirst)
							: Base64.encodeBlock(source, 0, read, window, 0));
				breakFirst = true;
			}
			if (!last && chunk < limit) {
				chunk = Math.min(chunk * 2, limit);
				source = new byte[chunk];
				window = new byte[(chunk + 2) / 3 * 4 + chunk / 57 * 2 + 8];
			}
		}
	}
	
	/** Encodes input[start..end) as base64 without line breaks into the output from outputStart,
	 * padding a partial last group. The output needs room for (end - start + 2) / 3 * 4 bytes.
	 *
	 * @param input
	 * @param start
	 * @param end
	 * @param output
	 * @param outputStart
	 * @return Position in the output after the last byte written. */
	public static final int encodeBlock(final byte[] input, final int start, final int end, final byte[] output, final int outputStart) {
		
		final int[] pairs = Base64.PAIRS_INT;
		final short[] shorts = Base64.PAIRS_SHORT;
		final byte[] symbols = Base64.SYMBOLS_BYTES;
		final int whole = end - (end - start) % 3;
		int target = outputStart;
		int source = start;
		for (final int fast = Math.min(whole, input.length - 2); source + 6 <= fast; source += 6, target += 8) {
			final long bits = (long) Base64.READ_LONG.get(input, source) >>> 16;
			Base64.WRITE_LONG.set(
					output,
					target,
					pairs[(int) (bits >>> 36) & 4095] | (long) pairs[(int) (bits >>> 24) & 4095] << 16 | (long) pairs[(int) (bits >>> 12) & 4095] << 32
							| (long) pairs[(int) bits & 4095] << 48);
		}
		for (; source < whole; source += 3) {
			final int bits = (input[source] & 0xFF) << 16 | (input[source + 1] & 0xFF) << 8 | input[source + 2] & 0xFF;
			Base64.WRITE_SHORT.set(output, target, shorts[bits >> 12]);
			Base64.WRITE_SHORT.set(output, target + 2, shorts[bits & 4095]);
			target += 4;
		}
		final int left = end - source;
		if (left == 1) {
			final int bits = (input[source] & 0xFF) << 16;
			output[target++] = symbols[bits >> 18];
			output[target++] = symbols[bits >> 12 & 63];
			output[target++] = '=';
			output[target++] = '=';
		} else if (left == 2) {
			final int bits = (input[source] & 0xFF) << 16 | (input[source + 1] & 0xFF) << 8;
			output[target++] = symbols[bits >> 18];
			output[target++] = symbols[bits >> 12 & 63];
			output[target++] = symbols[bits >> 6 & 63];
			output[target++] = '=';
		}
		return target;
	}
	
	/** Obsolete: use the JDK encoder, it gives the same output, is faster and allocates the same.
	 * <p>
	 * Same output as
	 * {@code java.util.Base64.getMimeEncoder(76, new byte[] { '\r', '\n' }).encode(input)}: lines
	 * of 76 columns, CRLF between lines, none after the last. The JDK encoder is stateless and safe
	 * for any number of threads, keep it in a static final field.
	 *
	 * <pre>
	 * private static final java.util.Base64.Encoder MIME = java.util.Base64.getMimeEncoder(76, new byte[]{
	 * 		'\r', '\n'
	 * });
	 *
	 * output.write(MIME.encode(buffer.toDirectArray()));
	 * </pre>
	 *
	 * @param input
	 * @return encoded bytes
	 * @deprecated use
	 *             {@code java.util.Base64.getMimeEncoder(76, new byte[] { '\r', '\n' }).encode(input)} */
	@Deprecated
	public static final byte[] encodeLines(final byte[] input) {
		
		if (input == null) {
			throw new java.lang.NullPointerException("base64 encoder - input bytes are null!");
		}
		return java.util.Base64.getMimeEncoder(76, new byte[]{
				'\r', '\n'
		}).encode(input);
		/** old code: <code>
		final int length = input.length;
		final byte[] output = new byte[(length + 2) / 3 * 4 + Math.max(0, length - 1) / 57 * 2];
		Base64.encodeLinesWindow(input, 0, length, output, false);
		return output;
		 * </code> */
	}
	
	// do the encoding
	private Base64() {
		
		// empty
	}
}
