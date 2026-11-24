package com.jobtrackr.common.persistence;

/** Converts embeddings to pgvector's text literal, e.g. {@code [0.12,-0.5,0.03]}, used with {@code ?::vector}. */
public final class PgVector {

    private PgVector() {
    }

    public static String toLiteral(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 10).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(vector[i]);
        }
        return sb.append(']').toString();
    }
}
