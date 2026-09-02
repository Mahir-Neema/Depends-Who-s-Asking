package com.securerag.ai;

import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Deterministic stand-in used when no OpenAI API key is configured (and in tests).
 * Same text always maps to the same unit vector; there is no semantic similarity,
 * which is fine for exercising the authorization pipeline.
 */
public class FakeEmbeddingClient implements EmbeddingClient {

    public static final int DIM = 1536;

    @Override
    public List<float[]> embed(List<String> texts) {
        return texts.stream().map(this::vectorFor).toList();
    }

    private float[] vectorFor(String text) {
        Random random = new Random(text.trim().toLowerCase(Locale.ROOT).hashCode());
        float[] v = new float[DIM];
        double norm = 0;
        for (int i = 0; i < DIM; i++) {
            v[i] = random.nextFloat() - 0.5f;
            norm += v[i] * v[i];
        }
        float scale = (float) Math.sqrt(norm);
        for (int i = 0; i < DIM; i++) {
            v[i] /= scale;
        }
        return v;
    }
}
