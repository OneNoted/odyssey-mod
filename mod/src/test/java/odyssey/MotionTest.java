package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.opengl.GL33.*;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.List;
import odyssey.preview.Gl;
import odyssey.preview.Letters;
import odyssey.ui.Motion;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

final class MotionTest {
    private static final int STEPS = 256;
    private static final String VERTEX = "#version 330\nvoid main() { gl_Position = vec4(vec2((gl_VertexID << 1) & 2, gl_VertexID & 2) * 2.0 - 1.0, 0.0, 1.0); }";

    @Test
    void theJavaCopyOfEveryCurveMatchesTheShader() throws IOException {
        Screen.gl();
        String shader = Gl.source("/assets/brand/shaders/ui.vsh"), function = shader.substring(shader.indexOf("vec2 offset("), shader.indexOf("void main() {\n    int at"));
        int program = Gl.program(VERTEX, "#version 330\nuniform float Length[5];\nout vec4 color;\n" + function
            + "void main() { int c = int(gl_FragCoord.y); float d = Length[c], t = floor(gl_FragCoord.x) / " + STEPS + ".0 * d * 1.1; color = vec4(offset(uint(c), t, d, vec2(100.0, -40.0), vec2(300.0, 900.0)), t, d); }", "");
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, STEPS, 5, 0, GL_RGBA, GL_FLOAT, (FloatBuffer) null);
        glBindFramebuffer(GL_FRAMEBUFFER, glGenFramebuffers());
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
        glViewport(0, 0, STEPS, 5);
        glDisable(GL_BLEND);
        glUseProgram(program);
        float[] lengths = new float[5];
        for (int curve = 0; curve < 5; curve++) lengths[curve] = Motion.length(curve);
        glUniform1fv(glGetUniformLocation(program, "Length"), lengths);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        FloatBuffer seen = MemoryUtil.memAllocFloat(STEPS * 5 * 4);
        glReadPixels(0, 0, STEPS, 5, GL_RGBA, GL_FLOAT, seen);
        for (int i = 0; i < STEPS * 5; i++) {
            int curve = i / STEPS;
            float t = seen.get(i * 4 + 2), d = seen.get(i * 4 + 3);
            assertEquals(Motion.offset(curve, t, d, 100, 300), seen.get(i * 4), .02f, "curve " + curve + " at " + t);
            assertEquals(Motion.offset(curve, t, d, -40, 900), seen.get(i * 4 + 1), .02f, "curve " + curve + " at " + t);
        }
    }

    @Test
    void speedIsTheSlopeOfTheCurve() {
        for (int curve = 1; curve < 5; curve++) {
            float d = Motion.length(curve);
            for (float t = .01f; t < d * .95f; t += .01f) {
                if (curve == Motion.LOOP && t % d > d - .002f) continue;
                float slope = (Motion.offset(curve, t + .001f, d, 100, 300) - Motion.offset(curve, t - .001f, d, 100, 300)) / .002f;
                assertEquals(slope, Motion.speed(curve, t, d, 100, 300), 25, "curve " + curve + " at " + t);
            }
        }
    }

    @Test
    void glidingEndsWithoutGoingTooFar() {
        float d = Motion.length(Motion.GLIDE);
        assertTrue(Motion.offset(Motion.GLIDE, d * .9999f, d, 500, 0) < 1, "it jumps at its end");
        for (float t = 0; t < d; t += .001f) assertTrue(Motion.offset(Motion.GLIDE, t, d, 500, 0) >= 0, "it goes too far at " + t);
    }
}
