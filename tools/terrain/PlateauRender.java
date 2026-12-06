import com.exiledradio.cavesandcliffsbackport.terrain.core.Beardifier;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ChunkFiller;
import com.exiledradio.cavesandcliffsbackport.terrain.core.ColumnCache;
import com.exiledradio.cavesandcliffsbackport.terrain.core.OverworldNoise;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders the terrain around one made-up plateau (Backport Core's PLATEAU terrain adaptation), without and with it:
 * shaded heightmaps side by side, and a cross-section through the middle (x along the image, y up; stone gray,
 * water blue, air white, the plateau's footprint marked red). Also prints the fill time with and without.
 * Usage: PlateauRender seed centerX centerZ size groundY margin depth out.png
 */
public final class PlateauRender {
    private static final int H = 384;

    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]);
        int cx = Integer.parseInt(a[1]);
        int cz = Integer.parseInt(a[2]);
        int size = Integer.parseInt(a[3]);
        int ground = Integer.parseInt(a[4]);
        int margin = Integer.parseInt(a[5]);
        int depth = Integer.parseInt(a[6]);
        File out = new File(a[7]);
        int minX = cx - size / 2;
        int minZ = cz - size / 2;
        int maxX = minX + size - 1;
        int maxZ = minZ + size - 1;
        List<Beardifier.Piece> pieces = new ArrayList<>();
        // In 16 x 16 parts, as the Dregora sites give them.
        for (int x = minX; x <= maxX; x += 16) {
            for (int z = minZ; z <= maxZ; z += 16) {
                pieces.add(Beardifier.Piece.plateau(x, z, Math.min(maxX, x + 15), Math.min(maxZ, z + 15), ground, margin, depth));
            }
        }
        int pad = margin + 32;
        int c0x = (minX - pad) >> 4;
        int c0z = (minZ - pad) >> 4;
        int c1x = (maxX + pad) >> 4;
        int c1z = (maxZ + pad) >> 4;
        int w = (c1x - c0x + 1) * 16;
        int d = (c1z - c0z + 1) * 16;
        OverworldNoise noise = new OverworldNoise(seed);
        ColumnCache columns = new ColumnCache(noise);
        ChunkFiller filler = new ChunkFiller(noise, columns);
        int[][] top = new int[2][w * d];
        int[][] fluid = new int[2][w * d];
        char[][] section = new char[2][w * H];
        int midZ = (minZ + maxZ) / 2;
        char[] blocks = new char[16 * 16 * H];
        long[] nanos = new long[2];
        int beardChunks = 0;
        for (int pass = 0; pass < 2; pass++) {
            for (int chx = c0x; chx <= c1x; chx++) {
                for (int chz = c0z; chz <= c1z; chz++) {
                    Beardifier b = pass == 0 ? null : Beardifier.forChunk(chx, chz, pieces);
                    if (b != null) {
                        beardChunks++;
                    }
                    long t = System.nanoTime();
                    filler.fill(chx, chz, blocks, b);
                    nanos[pass] += System.nanoTime() - t;
                    for (int lx = 0; lx < 16; lx++) {
                        for (int lz = 0; lz < 16; lz++) {
                            int col = (lx * 16 + lz) * H;
                            int ix = (chx - c0x) * 16 + lx;
                            int iz = (chz - c0z) * 16 + lz;
                            int t1 = -1;
                            int f = 0;
                            for (int y = H - 1; y >= 0; y--) {
                                int code = blocks[col + y];
                                if (code == ChunkFiller.AIR) {
                                    continue;
                                }
                                if (code == ChunkFiller.WATER || code == ChunkFiller.LAVA) {
                                    f = Math.max(f, 1);
                                    continue;
                                }
                                t1 = y;
                                break;
                            }
                            top[pass][ix * d + iz] = t1 - 64;
                            fluid[pass][ix * d + iz] = f;
                            if ((chz << 4) + lz == midZ) {
                                for (int y = 0; y < H; y++) {
                                    section[pass][ix * H + y] = blocks[col + y];
                                }
                            }
                        }
                    }
                }
            }
        }
        System.out.printf("area %d x %d blocks, %d chunks with the plateau; fill ms/chunk plain %.2f, levelled %.2f%n", w, d,
                beardChunks / 1, nanos[0] / 1e6 / ((c1x - c0x + 1) * (c1z - c0z + 1)),
                nanos[1] / 1e6 / ((c1x - c0x + 1) * (c1z - c0z + 1)));
        int secH = 320;
        BufferedImage img = new BufferedImage(w * 2 + 8, d + 8 + secH * 2 + 8, BufferedImage.TYPE_INT_RGB);
        for (int pass = 0; pass < 2; pass++) {
            int ox = pass * (w + 8);
            for (int ix = 0; ix < w; ix++) {
                for (int iz = 0; iz < d; iz++) {
                    int h = top[pass][ix * d + iz];
                    int west = ix > 0 ? top[pass][(ix - 1) * d + iz] : h;
                    int north = iz > 0 ? top[pass][ix * d + iz - 1] : h;
                    double shade = 1.0 + 0.08 * ((h - west) + (h - north));
                    int g = (int) Math.max(0, Math.min(255, ((h + 64) * 255.0 / 384.0) * shade + 20));
                    int rgb = fluid[pass][ix * d + iz] != 0 && h < 63 ? (g / 3) << 16 | (g / 2) << 8 | 200 : g << 16 | g << 8 | g;
                    int x = (c0x << 4) + ix;
                    int z = (c0z << 4) + iz;
                    if ((x == minX || x == maxX) && z >= minZ && z <= maxZ || (z == minZ || z == maxZ) && x >= minX && x <= maxX) {
                        rgb = 0xFF0000;
                    }
                    if (z == midZ) {
                        rgb = 0xFFFF00;
                    }
                    img.setRGB(ox + ix, iz, rgb);
                }
            }
            int oy = d + 8 + pass * (secH + 8);
            for (int ix = 0; ix < w; ix++) {
                int x = (c0x << 4) + ix;
                for (int yy = 0; yy < secH; yy++) {
                    int y = 319 - yy;
                    int code = section[pass][ix * H + (y + 64)];
                    int rgb = code == ChunkFiller.AIR ? 0xFFFFFF : code == ChunkFiller.WATER ? 0x3060E0
                            : code == ChunkFiller.LAVA ? 0xE06000 : 0x707070;
                    if (y == ground && x >= minX && x <= maxX) {
                        rgb = 0xFF0000;
                    }
                    img.setRGB(ix, oy + yy, rgb);
                }
            }
        }
        ImageIO.write(img, "png", out);
        System.out.println("wrote " + out);
    }
}
