package odyssey.preview;

import static org.lwjgl.opengl.GL33.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import odyssey.level.Fall;
import odyssey.level.Peaks;
import odyssey.level.Shelf;
import odyssey.level.Show;
import odyssey.ui.Paint;
import odyssey.ui.Ui;

public final class SkyGl {
    public static final int GAS = 0, BODY = 1, SKY = 2, DIM = 3, LAY = 4, CLOUDS = 5, SPECKS = 6, FALL = 7;
    private static final String[] INPUTS = {"Gas", "Body", "Peaks"};
    private final int[] programs = new int[8];
    private final int now, look, points, peaks;
    private final ByteBuffer moment = ByteBuffer.allocateDirect(Show.NOW).order(ByteOrder.nativeOrder()), lasting = ByteBuffer.allocateDirect(Show.LOOK).order(ByteOrder.nativeOrder());

    public SkyGl() throws IOException {
        String vertex = Gl.source("/assets/brand/shaders/ui.vsh"), fragment = Gl.source("/assets/brand/shaders/sky.fsh");
        for (int i = 0; i < programs.length; i++) {
            programs[i] = Gl.program(vertex, fragment, "#define BLUR 0\n#define PASS " + i + "\n");
            for (int unit = 0; unit < INPUTS.length; unit++) glUniform1i(glGetUniformLocation(programs[i], INPUTS[unit]), unit);
            for (int block = 0; block < 3; block++) {
                int found = glGetUniformBlockIndex(programs[i], block == 0 ? "SkyNow" : block == 1 ? "SkyLook" : "Fall");
                if (found != GL_INVALID_INDEX) glUniformBlockBinding(programs[i], found, block + 1);
            }
        }
        now = glGenBuffers();
        look = glGenBuffers();
        points = glGenVertexArrays();
        try (var in = SkyGl.class.getResourceAsStream("/assets/brand/peaks.png")) {
            peaks = Gl.texture(Peaks.WIDE, Peaks.TALL, Peaks.read(in), GL_RGBA);
        }
        for (int filter : new int[] {GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER}) glTexParameteri(GL_TEXTURE_2D, filter, GL_NEAREST);
    }

    private int pass(int kind, int w, int h, boolean sharp, int... inputs) { return pass(kind, Gl.brief(Gl.texture(w, h, null, GL_RGBA)), w, h, sharp, inputs); }

    private int pass(int kind, int target, int w, int h, boolean sharp, int... inputs) {
        int frame = Gl.frame();
        glBindTexture(GL_TEXTURE_2D, target);
        if (sharp) for (int filter : new int[] {GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER}) glTexParameteri(GL_TEXTURE_2D, filter, GL_NEAREST);
        glBindFramebuffer(GL_FRAMEBUFFER, frame);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
        glViewport(0, 0, w, h);
        glUseProgram(programs[kind]);
        for (int i = 0; i < inputs.length; i++) {
            glActiveTexture(GL_TEXTURE0 + i);
            glBindTexture(GL_TEXTURE_2D, inputs[i]);
        }
        glActiveTexture(GL_TEXTURE2);
        glBindTexture(GL_TEXTURE_2D, peaks);
        glActiveTexture(GL_TEXTURE0);
        if (kind == SKY || kind == LAY || kind == FALL) {
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        } else glDisable(GL_BLEND);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glDisable(GL_BLEND);
        return target;
    }

    int shelf(Ui view) {
        int before = glGetInteger(GL_VERTEX_ARRAY_BINDING), target = Gl.brief(Gl.texture(Show.SHELF_WIDTH, Show.SHELF_HEIGHT, null, GL_RGBA));
        glBindVertexArray(points);
        glBindFramebuffer(GL_FRAMEBUFFER, Gl.frame());
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
        glViewport(0, 0, Show.SHELF_WIDTH, Show.SHELF_HEIGHT);
        glClearColor(0, 0, 0, 0);
        glClear(GL_COLOR_BUFFER_BIT);
        glDisable(GL_BLEND);
        glUseProgram(programs[BODY]);
        glActiveTexture(GL_TEXTURE2);
        glBindTexture(GL_TEXTURE_2D, peaks);
        glActiveTexture(GL_TEXTURE0);
        for (Paint.Body body : view.bodies()) {
            Shelf.look(lasting, body, view.theme().main, view.theme().accent);
            Shelf.now(moment, body, 1);
            send();
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
        glBindVertexArray(before);
        return target;
    }

    private void send() {
        glBindBufferBase(GL_UNIFORM_BUFFER, 1, now);
        glBufferData(GL_UNIFORM_BUFFER, moment, GL_DYNAMIC_DRAW);
        glBindBufferBase(GL_UNIFORM_BUFFER, 2, look);
        glBufferData(GL_UNIFORM_BUFFER, Show.LOOK, GL_DYNAMIC_DRAW);
        glBufferSubData(GL_UNIFORM_BUFFER, 0, lasting);
    }

    public ByteBuffer fall(Fall fall, float t, int main, int accent, int world, int w, int h, int dot) {
        int before = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        glBindVertexArray(points);
        ByteBuffer data = ByteBuffer.allocateDirect(Fall.SIZE).order(ByteOrder.nativeOrder());
        fall.write(data, w, h, dot, t, main, accent);
        glBindBufferBase(GL_UNIFORM_BUFFER, 3, now);
        glBufferData(GL_UNIFORM_BUFFER, data, GL_DYNAMIC_DRAW);
        int haze = pass(CLOUDS, w / fall.step(), h / fall.step(), false), dust = pass(SPECKS, Math.ceilDiv(w, dot), Math.ceilDiv(h, dot), true);
        int[] area = fall.area(w, h);
        glEnable(GL_SCISSOR_TEST);
        glScissor(area[0], h - area[1] - area[3], area[2], area[3]);
        pass(FALL, world, w, h, false, haze, dust);
        glDisable(GL_SCISSOR_TEST);
        return read(w, h, before);
    }

    public ByteBuffer draw(Show show, float t, int main, int accent, int world, int w, int h, boolean light) {
        int shrink = light ? Show.shrink(h) : 1, step = Show.step(light, shrink);
        int before = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        glBindVertexArray(points);
        show.size(w, h);
        show.look(lasting, main, accent, step, shrink);
        show.now(moment, t, shrink);
        send();
        int gas = pass(GAS, w / shrink / step, h / shrink / step, false), side = pass(BODY, Peaks.SIDE, Peaks.HIGHEST, true);
        if (shrink == 1) pass(SKY, world, w, h, false, gas, side);
        else pass(LAY, world, w, h, false, pass(DIM, w / shrink, h / shrink, true, gas, side));
        return read(w, h, before);
    }

    private static ByteBuffer read(int w, int h, int before) {
        ByteBuffer pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        Gl.tidy();
        int error = glGetError();
        glBindVertexArray(before);
        if (error != 0) throw new IllegalStateException("OpenGL error " + error);
        return pixels;
    }
}
