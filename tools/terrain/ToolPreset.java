import com.exiledradio.cavesandcliffsbackport.terrain.core.Presets;

/** -Dpreset=normal|large_biomes|amplified for the checks and benchmarks (default normal). */
final class ToolPreset {
    private ToolPreset() {
    }

    static final int PRESET;

    static {
        String name = System.getProperty("preset", "normal");
        int p = Presets.byName(name);
        if (p < 0) {
            throw new IllegalArgumentException("unknown preset " + name);
        }
        PRESET = p;
        if (p != Presets.NORMAL) {
            System.out.println("preset " + Presets.name(p));
        }
    }
}
