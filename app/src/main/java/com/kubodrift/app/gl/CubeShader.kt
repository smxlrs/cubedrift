package com.kubodrift.app.gl

import android.opengl.GLES20

/**
 * Clean GLSL ES 2.0 Blinn-Phong + dual-tone fill + soft Fresnel rim shader.
 */
object CubeShader {

    const val VERTEX_SHADER = """
        uniform mat4 uMVPMatrix;
        uniform mat4 uModelMatrix;

        attribute vec3 aPosition;
        attribute vec3 aNormal;

        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;

        void main() {
            vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
            vWorldPos = worldPos.xyz;
            vWorldNormal = normalize(mat3(uModelMatrix) * aNormal);
            gl_Position = uMVPMatrix * vec4(aPosition, 1.0);
        }
    """

    const val FRAGMENT_SHADER = """
        precision mediump float;

        uniform vec3 uColor;
        uniform vec3 uCameraPos;
        uniform float uAlpha;
        uniform float uShininess;
        uniform float uSpecularStrength;
        uniform float uUnlit;

        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;

        void main() {
            if (uUnlit > 0.5) {
                gl_FragColor = vec4(uColor, uAlpha);
                return;
            }

            vec3 N = normalize(vWorldNormal);
            if (!gl_FrontFacing) {
                N = -N;
            }
            vec3 V = normalize(uCameraPos - vWorldPos);

            // Key light (warm studio softbox upper-front-right)
            vec3 L1 = normalize(vec3(5.0, 7.5, 6.5));
            float diff1 = max(dot(N, L1), 0.0);
            vec3 H1 = normalize(L1 + V);
            float spec1 = pow(max(dot(N, H1), 0.0), uShininess);

            // Cool fill light (lower-left-front)
            vec3 L2 = normalize(vec3(-6.0, -2.5, 5.0));
            float diff2 = max(dot(N, L2), 0.0);

            // Soft rim light for premium dark-mode silhouette separation
            float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0);

            vec3 ambient = uColor * 0.34;
            vec3 diffuse = uColor * (diff1 * 0.72 + diff2 * 0.24);
            vec3 spec = vec3(1.0) * spec1 * uSpecularStrength;
            vec3 rimColor = mix(uColor, vec3(0.45, 0.78, 1.0), 0.65) * rim * 0.20;

            vec3 finalColor = ambient + diffuse + spec + rimColor;
            gl_FragColor = vec4(clamp(finalColor, 0.0, 1.0), uAlpha);
        }
    """

    const val BG_VERTEX_SHADER = """
        attribute vec2 aPos;
        varying vec2 vUv;
        void main() {
            vUv = aPos * 0.5 + 0.5;
            gl_Position = vec4(aPos, 0.0, 1.0);
        }
    """

    const val BG_FRAGMENT_SHADER = """
        precision mediump float;
        varying vec2 vUv;
        uniform float uAspect;
        uniform float uLightMode;
        uniform vec2 uBgCenter;

        void main() {
            vec2 p = vUv - uBgCenter;
            p.x *= uAspect;
            float dist = length(p);

            // Dark mode: exact match to DarkCubePalette.background (#090D16)
            vec3 darkBase = vec3(0.0353, 0.0510, 0.0863);
            float darkCyan = smoothstep(0.58, 0.0, dist);
            float darkIndigo = smoothstep(0.86, 0.05, dist);
            vec3 darkCol = mix(darkBase, vec3(0.075, 0.115, 0.215), darkIndigo * 0.48);
            darkCol += vec3(0.028, 0.092, 0.138) * darkCyan * 0.55;

            // Light mode: crisp porcelain studio match to LightCubePalette.background (#F1F5FA)
            vec3 lightBase = vec3(0.9451, 0.9608, 0.9804);
            float lightGlow = smoothstep(0.72, 0.0, dist);
            float lightHalo = smoothstep(0.92, 0.08, dist);
            vec3 lightCol = mix(lightBase, vec3(0.875, 0.918, 0.976), lightHalo * 0.42);
            lightCol = mix(lightCol, vec3(0.975, 0.988, 1.0), lightGlow * 0.65);

            vec3 col = mix(darkCol, lightCol, clamp(uLightMode, 0.0, 1.0));
            gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw RuntimeException("Shader link failed: $log")
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw RuntimeException("Shader compile failed: $log")
        }
        return shader
    }
}
