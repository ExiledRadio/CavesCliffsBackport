package com.exiledradio.cavesandcliffsbackport.terrain.core;

/**
 * 26.3's NoiseStack: the same Perlin octaves as {@link DoubleNoise} and {@link BlendedNoise} (same seeds, same
 * permutations), summed in floats with 26.3's amplitudes and in its order. A value differs from the double one in
 * about its seventh digit.
 */
final class FloatNoise {
    private static final double INPUT_FACTOR = 1.0181268882175227D;

    private final ImprovedNoise[] layers;
    private final double[] frequency;
    private final float[] amplitude;
    /** The blended terrain noise's y smear per layer, or null. */
    private final double[] smear;

    private FloatNoise(ImprovedNoise[] layers, double[] frequency, float[] amplitude, double[] smear) {
        this.layers = layers;
        this.frequency = frequency;
        this.amplitude = amplitude;
        this.smear = smear;
    }

    /** NormalNoise.createParity(firstOctave, modifiers).create: both stacks' octaves in turn, lowest first. */
    static FloatNoise normal(OctaveNoise first, OctaveNoise second, int firstOctave, double[] modifiers) {
        int count = modifiers.length;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        int used = 0;
        for (int i = 0; i < count; i++) {
            if (modifiers[i] != 0.0D) {
                min = Math.min(min, i);
                max = Math.max(max, i);
                used++;
            }
        }
        // computeParityBaseAmplitude: what 1.18.2's value factor is, over the one 26.3 normalizes with.
        double parity = 0.5D * 0.3333333333333333D / (0.1D * (1.0D + 1.0D / (double) (max - min + 1)));
        double normalization = normalization(octaves(1.0D, modifiers));
        double[] octave = octaves(normalization == 0.0D ? 1.0D : parity / normalization, modifiers);
        double factor = normalization(octave);
        ImprovedNoise[] layers = new ImprovedNoise[used * 2];
        double[] frequency = new double[used * 2];
        float[] amplitude = new float[used * 2];
        double f = Math.pow(2.0D, (double) firstOctave);
        int n = 0;
        for (int i = 0; i < count; i++) {
            if (modifiers[i] != 0.0D) {
                float value = (float) (factor * octave[i]);
                layers[n] = first.level(i);
                frequency[n] = f;
                amplitude[n++] = value;
                layers[n] = second.level(i);
                frequency[n] = f * INPUT_FACTOR;
                amplitude[n++] = value;
            }
            f *= 2.0D;
        }
        return new FloatNoise(layers, frequency, amplitude, null);
    }

    /** NormalNoise.buildOctaves: each octave's amplitude. */
    private static double[] octaves(double base, double[] modifiers) {
        int count = modifiers.length;
        double amplitude = base * (Math.pow(0.5D, (double) (-(count - 1))) / (Math.pow(0.5D, (double) (-count)) - 1.0D));
        double[] out = new double[count];
        for (int i = 0; i < count; i++) {
            out[i] = amplitude * modifiers[i];
            amplitude *= 0.5D;
        }
        return out;
    }

    /** NormalNoise.computeNormalizationFactor. */
    private static double normalization(double[] octave) {
        double target = 0.0D;
        double variance = 0.0D;
        for (double d : octave) {
            target += Math.abs(d);
            double deviation = 0.2702247831245211D * Math.abs(d);
            variance += deviation * deviation;
        }
        double input = Math.sqrt(variance);
        return input == 0.0D ? 0.0D : target * 0.3333333333333333D / (input * Math.sqrt(2.0D));
    }

    /** BlendedNoise.createFbm: octaves from the highest frequency (1) down, each half the last's and twice its weight. */
    static FloatNoise blended(ImprovedNoise[] fromTop, double smearY, double value) {
        int count = fromTop.length;
        double[] frequency = new double[count];
        float[] amplitude = new float[count];
        double[] smear = new double[count];
        double f = 1.0D;
        value /= Math.pow(2.0D, (double) count) - 1.0D;
        for (int i = 0; i < count; i++) {
            frequency[i] = f;
            amplitude[i] = (float) value;
            smear[i] = smearY * f;
            f /= 2.0D;
            value *= 2.0D;
        }
        return new FloatNoise(fromTop, frequency, amplitude, smear);
    }

    /** NoiseStack.get at a point. */
    float get(double x, double y, double z) {
        float sum = 0.0F;
        ImprovedNoise[] layers = this.layers;
        for (int i = 0; i < layers.length; i++) {
            double f = frequency[i];
            sum += amplitude[i] * layers[i].noiseF(OctaveNoise.wrap(x * f), OctaveNoise.wrap(y * f), OctaveNoise.wrap(z * f));
        }
        return sum;
    }

    /**
     * NoiseStack.addToVolume at one block: the scale is multiplied by the octave's frequency first, which can round
     * the position differently from {@link #get}.
     */
    float at(int x, int y, int z, double xzScale, double yScale) {
        float sum = 0.0F;
        ImprovedNoise[] layers = this.layers;
        for (int i = 0; i < layers.length; i++) {
            double xz = xzScale * frequency[i];
            double oy = (double) y * (yScale * frequency[i]);
            double wx = OctaveNoise.wrap((double) x * xz);
            double wy = OctaveNoise.wrap(oy);
            double wz = OctaveNoise.wrap((double) z * xz);
            sum += amplitude[i] * (smear == null ? layers[i].noiseF(wx, wy, wz) : layers[i].noiseF(wx, wy, wz, smear[i], oy));
        }
        return sum;
    }
}
