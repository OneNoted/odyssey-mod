package odyssey.preview;

import static org.lwjgl.opengl.GL33.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import odyssey.map.Tiles;
import odyssey.map.Worker;
import odyssey.map.WorldMap;
import odyssey.ui.Chart;
import odyssey.ui.Quads;
import odyssey.ui.Ui;
import org.lwjgl.egl.EGL;
import org.lwjgl.egl.EGL15;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

public final class Gl {
    private final int ui, down, across, along, clouds, backdrop, frame, quads, texels, chart, spots, atlas;
    private final int[] fonts;
    private final int picture, faces;
    private SkyGl sky;
    public float drift;
    private static final List<Integer> TEXTURES = new ArrayList<>(), FRAMES = new ArrayList<>();

    public Gl(List<BufferedImage> pages) throws IOException {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            long display = EGL15.eglGetDisplay(EGL15.EGL_DEFAULT_DISPLAY);
            if (!EGL15.eglInitialize(display, stack.mallocInt(1), stack.mallocInt(1))) throw new IllegalStateException("No EGL display");
            EGL15.eglBindAPI(EGL15.EGL_OPENGL_API);
            var config = stack.mallocPointer(1);
            EGL15.eglChooseConfig(display, stack.ints(EGL15.EGL_RENDERABLE_TYPE, EGL15.EGL_OPENGL_BIT, EGL15.EGL_SURFACE_TYPE, 0, EGL15.EGL_NONE), config, stack.mallocInt(1));
            long context = EGL15.eglCreateContext(display, config.get(0), 0, stack.ints(EGL15.EGL_CONTEXT_MAJOR_VERSION, 3, EGL15.EGL_CONTEXT_MINOR_VERSION, 3,
                EGL15.EGL_CONTEXT_OPENGL_PROFILE_MASK, EGL15.EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT, EGL15.EGL_NONE));
            EGL15.eglMakeCurrent(display, 0, 0, context);
        }
        EGL.getCapabilities();
        GL.createCapabilities();
        String vertex = source("/assets/brand/shaders/ui.vsh"), fragment = source("/assets/brand/shaders/ui.fsh");
        ui = program(vertex, fragment, "");
        down = program(vertex, fragment, "#define BLUR 0\n");
        across = program(vertex, fragment, "#define BLUR 1\n");
        along = program(vertex, fragment, "#define BLUR 2\n");
        clouds = program(vertex, fragment, "#define BLUR 3\n");
        backdrop = program(vertex, source("/backdrop.fsh"), "#define BLUR 0\n");
        glBindVertexArray(glGenVertexArrays());
        glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
        frame = glGenBuffers();
        quads = glGenBuffers();
        glBindBuffer(GL_TEXTURE_BUFFER, quads);
        glBufferData(GL_TEXTURE_BUFFER, Quads.MAX * Quads.BYTES, GL_DYNAMIC_DRAW);
        texels = glGenTextures();
        glBindTexture(GL_TEXTURE_BUFFER, texels);
        glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA8, quads);
        chart = glGenBuffers();
        glBindBuffer(GL_TEXTURE_BUFFER, chart);
        glBufferData(GL_TEXTURE_BUFFER, Chart.MAX * Quads.BYTES, GL_DYNAMIC_DRAW);
        spots = glGenTextures();
        glBindTexture(GL_TEXTURE_BUFFER, spots);
        glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA8, chart);
        atlas = texture(Tiles.WIDE, Tiles.TALL, null, GL_RGBA);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 16, 0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 4, GL_UNSIGNED_BYTE, true, 16, 12);
        fonts = pages.stream().mapToInt(Gl::font).toArray();
        picture = font(Folk.picture());
        faces = font(Folk.faces());
    }

    public static String source(String path) throws IOException {
        try (InputStream in = Gl.class.getResourceAsStream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public static int program(String vertex, String fragment, String defines) {
        int program = glCreateProgram();
        for (int kind : new int[] {GL_VERTEX_SHADER, GL_FRAGMENT_SHADER}) {
            int shader = glCreateShader(kind);
            glShaderSource(shader, (kind == GL_VERTEX_SHADER ? vertex : fragment).replaceFirst("#version 330\n", "#version 330\n" + defines));
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0) throw new IllegalStateException(glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
        }
        glBindAttribLocation(program, 0, "Position");
        glBindAttribLocation(program, 1, "Color");
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == 0) throw new IllegalStateException(glGetProgramInfoLog(program));
        glUseProgram(program);
        for (int i = 0; i < 6; i++) glUniform1i(glGetUniformLocation(program, "Sampler" + i), i < 3 ? i : i + 1);
        glUniform1i(glGetUniformLocation(program, "UiQuads"), 3);
        int block = glGetUniformBlockIndex(program, "UiFrame");
        if (block != GL_INVALID_INDEX) glUniformBlockBinding(program, block, 0);
        return program;
    }

    private static int font(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        ByteBuffer data = MemoryUtil.memAlloc(w * h * 4);
        for (int argb : image.getRGB(0, 0, w, h, null, 0, w)) data.putInt(Integer.reverseBytes(argb << 8 | argb >>> 24));
        int texture = texture(w, h, data.flip(), GL_RGBA);
        MemoryUtil.memFree(data);
        return texture;
    }

    public static int brief(int texture) {
        TEXTURES.add(texture);
        return texture;
    }

    static int frame() {
        FRAMES.add(glGenFramebuffers());
        return FRAMES.getLast();
    }

    static void tidy() {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        TEXTURES.forEach(org.lwjgl.opengl.GL11::glDeleteTextures);
        FRAMES.forEach(org.lwjgl.opengl.GL30::glDeleteFramebuffers);
        TEXTURES.clear();
        FRAMES.clear();
    }

    public static int texture(int w, int h, ByteBuffer data, int format) {
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, format, GL_UNSIGNED_BYTE, data);
        for (int filter : new int[] {GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER}) glTexParameteri(GL_TEXTURE_2D, filter, GL_LINEAR);
        for (int wrap : new int[] {GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T}) glTexParameteri(GL_TEXTURE_2D, wrap, GL_CLAMP_TO_EDGE);
        return texture;
    }

    private static int pass(int program, int from, int w, int h) {
        int target = brief(texture(w, h, null, GL_RGBA));
        glBindFramebuffer(GL_FRAMEBUFFER, frame());
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
        glViewport(0, 0, w, h);
        glUseProgram(program);
        bind(0, from);
        glDisable(GL_BLEND);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        return target;
    }

    private static void behind(int target, int w, int h) throws IOException {
        BufferedImage image = javax.imageio.ImageIO.read(Path.of(System.getProperty("behind")).toFile());
        ByteBuffer data = MemoryUtil.memAlloc(w * h * 4);
        for (int y = h - 1; y >= 0; y--) for (int x = 0; x < w; x++) data.putInt(Integer.reverseBytes(image.getRGB(x * image.getWidth() / w, y * image.getHeight() / h) << 8 | 255));
        glBindTexture(GL_TEXTURE_2D, target);
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, data.flip());
    }

    private static void bind(int unit, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glActiveTexture(GL_TEXTURE0);
    }

    private void settle(Ui view) {
        WorldMap map = WorldMap.get();
        map.rest();
        for (int i = 0; i < 400 && (i < 3 || !map.settled()); i++) {
            view.again();
            Worker.finish();
            glBindTexture(GL_TEXTURE_2D, atlas);
            if (map.tiles() != null) map.tiles().send((pixels, x, y, side) -> glTexSubImage2D(GL_TEXTURE_2D, 0, x, y, side, side, GL_RGBA, GL_UNSIGNED_BYTE, pixels));
        }
        view.again();
        view.again();
        view.chart().touch();
        glBindBuffer(GL_TEXTURE_BUFFER, chart);
        view.chart().send((from, data) -> glBufferSubData(GL_TEXTURE_BUFFER, from, data));
    }

    public ByteBuffer draw(Ui view, int w, int h, boolean bright) throws IOException {
        if (view.chart() != null) settle(view);
        int shelf = 0;
        if (!view.bodies().isEmpty()) {
            if (sky == null) sky = new SkyGl();
            shelf = sky.shelf(view);
        }
        glUseProgram(backdrop);
        glUniform2f(glGetUniformLocation(backdrop, "Size"), w, h);
        glUniform1i(glGetUniformLocation(backdrop, "Bright"), bright ? 1 : 0);
        int main = pass(backdrop, 0, w, h), small = Math.max(1, w * 135 / h);
        if (System.getProperty("behind") != null) behind(main, w, h);
        int screen = glGetInteger(GL_FRAMEBUFFER_BINDING), blur = pass(down, pass(down, main, w / 4, h / 4), small, 135);
        for (int i = 0; i < 2; i++) blur = pass(along, pass(across, blur, small, 135), small, 135);

        ByteBuffer calm = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).put(view.frame().rewind());
        glBindBufferBase(GL_UNIFORM_BUFFER, 0, frame);
        glBufferData(GL_UNIFORM_BUFFER, calm.putFloat(0, drift).putInt(12, drift == 0 ? 4 : 0).flip(), GL_DYNAMIC_DRAW);
        int haze = pass(clouds, blur, Math.max(1, w / 4), Math.max(1, h / 4));

        glBindFramebuffer(GL_FRAMEBUFFER, screen);
        glViewport(0, 0, w, h);
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        glUseProgram(ui);
        glBindBufferBase(GL_UNIFORM_BUFFER, 0, frame);
        glBufferData(GL_UNIFORM_BUFFER, view.frame().rewind(), GL_DYNAMIC_DRAW);
        glBindBuffer(GL_TEXTURE_BUFFER, quads);
        glBufferSubData(GL_TEXTURE_BUFFER, 0, view.quads.data());
        glActiveTexture(GL_TEXTURE3);
        glBindTexture(GL_TEXTURE_BUFFER, texels);
        bind(2, blur);
        int icons = view.tray() instanceof Shapes shapes ? brief(texture(Shapes.ACROSS * shapes.size(), Shapes.ACROSS * shapes.size(), shapes.pixels(), GL_RGBA)) : blur;
        bind(4, icons);
        bind(5, faces);
        bind(6, haze);
        for (int layer = 0; layer < view.quads.layers(); layer++) {
            boolean charted = view.quads.chart(layer);
            int first = charted ? 1 : view.quads.first(layer), page = (charted ? view.chart().pair() : view.quads.pair(layer)) * 2, count = charted ? view.chart().count() - 1 : view.quads.first(layer + 1) - first;
            glActiveTexture(GL_TEXTURE3);
            glBindTexture(GL_TEXTURE_BUFFER, charted ? spots : texels);
            bind(2, charted ? atlas : blur);
            bind(0, page(page));
            bind(1, page + 1 == Quads.SHELF ? shelf : page(page + 1));
            ByteBuffer corners = MemoryUtil.memAlloc(96);
            for (int i : new int[] {0, 1, 2, 2, 3, 0}) corners.putFloat(i / 2).putFloat((i + 1) / 2 % 2).putFloat(0).put((byte) (first >> 8)).put((byte) first).put((byte) 0).put((byte) 255);
            glBufferData(GL_ARRAY_BUFFER, corners.flip(), GL_STREAM_DRAW);
            MemoryUtil.memFree(corners);
            glDrawArraysInstanced(GL_TRIANGLES, 0, 6, count);
        }
        glEnable(GL_SCISSOR_TEST);
        int dot = view.dot();
        for (var item : view.items()) {
            int left = item.x() + Math.round(view.shift(item, false)), top = item.y() + Math.round(view.shift(item, true)), wide = item.w() * dot, tall = item.h() * dot, size = Math.min(wide, tall) / 16;
            if (!view.shown()) continue;
            int hash = item.icon().hashCode() * 0x9E3779B1, x0 = item.clip0() & 0xFFFF, y0 = item.clip0() >>> 16, x1 = item.clip1() & 0xFFFF, y1 = item.clip1() >>> 16;
            left += (wide - size * 16) / 2;
            top += (tall - size * 16) / 2;
            for (int i = 0; i < 3; i++) {
                int inset = i == 0 ? 2 : 3, px = Math.max(x0, left + inset * size), py = Math.max(y0, top + inset * size), qx = Math.min(x1, left + (16 - inset) * size), qy = Math.min(y1, top + (i == 2 ? 6 : 16 - inset) * size);
                if (qx <= px || qy <= py) continue;
                float tone = i == 0 ? .16f : i == 1 ? .62f : .85f;
                glScissor(px, h - qy, qx - px, qy - py);
                glClearColor(tone * (.55f + (hash >>> 8 & 255) / 560f), tone * (.55f + (hash >>> 16 & 255) / 560f), tone * (.55f + (hash >>> 24) / 560f), 1);
                glClear(GL_COLOR_BUFFER_BIT);
            }
        }
        glDisable(GL_SCISSOR_TEST);
        ByteBuffer pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        tidy();
        int error = glGetError();
        if (error != 0) throw new IllegalStateException("OpenGL error " + error);
        return pixels;
    }

    private int page(int page) { return page == Quads.PICTURE ? picture : fonts[Math.min(page, fonts.length - 1)]; }

    public static void png(Path out, ByteBuffer pixels, int w, int h) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (DeflaterOutputStream zip = new DeflaterOutputStream(packed, new Deflater(1), 1 << 16)) {
            byte[] row = new byte[w * 3 + 1];
            for (int y = h - 1; y >= 0; y--) {
                for (int x = 0; x < w; x++) for (int c = 0; c < 3; c++) row[x * 3 + c + 1] = pixels.get((y * w + x) * 4 + c);
                zip.write(row);
            }
        }
        ByteBuffer file = ByteBuffer.allocate(packed.size() + 57).putLong(0x89504E470D0A1A0AL);
        chunk(file, "IHDR", ByteBuffer.allocate(13).putInt(w).putInt(h).put((byte) 8).put((byte) 2).array());
        chunk(file, "IDAT", packed.toByteArray());
        chunk(file, "IEND", new byte[0]);
        Files.write(out, file.array());
    }

    private static void chunk(ByteBuffer file, String name, byte[] body) {
        CRC32 sum = new CRC32();
        sum.update(name.getBytes(StandardCharsets.US_ASCII));
        sum.update(body);
        file.putInt(body.length).put(name.getBytes(StandardCharsets.US_ASCII)).put(body).putInt((int) sum.getValue());
    }
}
