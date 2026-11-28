package com.devisri.seatlock.booking;

import java.security.SecureRandom;

/**
 * Random, unguessable references people can read out loud or type: no 0/O, 1/I/L or U, so nothing is mistaken.
 * A booking reference ("SL-7K3PQ9XD", 8 characters from 30) has about 656 billion values, so with the rate limit
 * nobody can find other people's bookings by guessing; a ticket reference has 12 characters.
 */
public final class References {

    private static final char[] ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private References() {
    }

    public static String booking() {
        return "SL-" + random(8);
    }

    public static String ticket() {
        return "TKT-" + random(4) + "-" + random(4) + "-" + random(4);
    }

    /** {@code length} random characters from the readable alphabet (also used for simulated gateway ids). */
    public static String random(int length) {
        char[] chars = new char[length];
        for (int i = 0; i < length; i++) {
            chars[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
        }
        return new String(chars);
    }
}
