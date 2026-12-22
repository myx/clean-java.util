/*
 * Created on 17.08.2013
 *
 * moved from ae3.api/ru.myx.ae3.help package @ 20211105
 */
package ru.myx.util;

import java.util.HexFormat;

/** Hexadecimal (base 16) codec, lower case digits.
 * <p>
 * Encoding is obsolete, see {@link #encode(byte[])}. Decoding stays: where
 * {@code java.util.HexFormat.of().parseHex(text)} throws, it keeps the last digit of an odd length
 * as the high half of the last byte, and counts every character that is not a lower case hex digit
 * as zero.
 *
 * @author myx */
public final class Base16 {
	
	private static final char[] CHARS_BASE16 = "0123456789abcdef".toCharArray();
	
	private static final int[] XLATDE16 = new int[256];
	
	private static final int[] HIGH_NIBBLE = new int[256];
	
	private static final int[] LOW_NIBBLE = new int[256];
	
	private static final HexFormat FORMAT = HexFormat.of();
	
	static {
		for (int i = Base16.CHARS_BASE16.length - 1; i >= 0; --i) {
			Base16.XLATDE16[Base16.CHARS_BASE16[i]] = i;
		}
		for (int i = 0; i < 256; ++i) {
			Base16.HIGH_NIBBLE[i] = (Base16.XLATDE16[i] & 0x0F) << 4;
			Base16.LOW_NIBBLE[i] = Base16.XLATDE16[i] & 0x0F;
		}
	}
	
	/** Decodes a string of hex digits.
	 *
	 * @param input
	 * @return Decoded bytes, one for each two characters. */
	public static byte[] decode(final String input) {
		
		final int inputLength = input.length();
		if (inputLength == 0) {
			return new byte[0];
		}
		final byte[] result = new byte[(inputLength + 1) / 2];
		int target = 0;
		int source = 0;
		for (final int whole = inputLength - 1; source < whole; source += 2) {
			result[target++] = (byte) (Base16.HIGH_NIBBLE[input.charAt(source)] | Base16.LOW_NIBBLE[input.charAt(source + 1)]);
		}
		if (source < inputLength) {
			result[target] = (byte) Base16.HIGH_NIBBLE[input.charAt(source)];
		}
		return result;
	}
	
	/** Obsolete: use the JDK, it gives the same output, is as fast and allocates half as much.
	 * <p>
	 * Same output as {@code java.util.HexFormat.of().formatHex(bytes)}: lower case digits, no
	 * delimiter. {@code HexFormat.of()} is a shared constant instance, stateless and safe for any
	 * number of threads, so it needs no field of its own.
	 *
	 * <pre>
	 *
	 * final String hex = java.util.HexFormat.of().formatHex(digest.digest());
	 * </pre>
	 *
	 * Decoding is not replaced: {@link #decode(String)} accepts odd length and bad digits, while
	 * {@code HexFormat.of().parseHex(text)} throws on them.
	 *
	 * @param bytes
	 * @return string
	 * @deprecated use {@code java.util.HexFormat.of().formatHex(bytes)} */
	@Deprecated
	public static final String encode(final byte[] bytes) {
		
		if (bytes == null) {
			throw new java.lang.NullPointerException("base16 encoder - input bytes are null!");
		}
		return java.util.HexFormat.of().formatHex(bytes);
		/** old code: <code>
		 return Base16.FORMAT.formatHex(bytes);
		 * </code> */
	}
	
}
