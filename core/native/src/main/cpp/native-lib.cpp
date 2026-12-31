#include <jni.h>
#include <string>
#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include <android/log.h>

#ifndef EGL_OPENGL_ES2_BIT
#define EGL_OPENGL_ES2_BIT 0x40
#endif

static std::string jstr(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string r(c ? c : "");
    if (c) env->ReleaseStringUTFChars(s, c);
    return r;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_expressivecalculator_NativeBridge_version(JNIEnv* env, jobject) {
    return env->NewStringUTF("1.1");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_expressivecalculator_NativeBridge_checkGlsl(JNIEnv* env, jobject, jstring jVert, jstring jFrag) {
    std::string vert = jstr(env, jVert);
    std::string frag = jstr(env, jFrag);

    EGLDisplay dpy = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (dpy == EGL_NO_DISPLAY) return env->NewStringUTF("ERROR: no EGL display");
    EGLint major = 0, minor = 0;
    if (!eglInitialize(dpy, &major, &minor)) {
        return env->NewStringUTF("ERROR: eglInitialize failed");
    }

    EGLint cfgAttribs[] = {
        EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_NONE
    };
    EGLConfig cfg = nullptr;
    EGLint numCfg = 0;
    if (!eglChooseConfig(dpy, cfgAttribs, &cfg, 1, &numCfg) || numCfg < 1) {
        eglTerminate(dpy);
        return env->NewStringUTF("ERROR: eglChooseConfig failed");
    }

    EGLint pbAttribs[] = { EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE };
    EGLSurface surf = eglCreatePbufferSurface(dpy, cfg, pbAttribs);
    if (surf == EGL_NO_SURFACE) {
        eglTerminate(dpy);
        return env->NewStringUTF("ERROR: eglCreatePbufferSurface failed");
    }

    EGLint ctxAttribs[] = { EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE };
    EGLContext ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, ctxAttribs);
    if (ctx == EGL_NO_CONTEXT) {
        eglDestroySurface(dpy, surf);
        eglTerminate(dpy);
        return env->NewStringUTF("ERROR: eglCreateContext failed");
    }
    if (!eglMakeCurrent(dpy, surf, surf, ctx)) {
        eglDestroyContext(dpy, ctx);
        eglDestroySurface(dpy, surf);
        eglTerminate(dpy);
        return env->NewStringUTF("ERROR: eglMakeCurrent failed");
    }

    std::string result = "OK";

    auto compile = [&](GLenum type, const std::string& src) -> GLuint {
        GLuint sh = glCreateShader(type);
        const char* cs = src.c_str();
        glShaderSource(sh, 1, &cs, nullptr);
        glCompileShader(sh);
        GLint ok = 0;
        glGetShaderiv(sh, GL_COMPILE_STATUS, &ok);
        if (!ok) {
            char log[1024];
            GLsizei len = 0;
            glGetShaderInfoLog(sh, sizeof(log), &len, log);
            result = "ERROR: shader compile failed: ";
            result += std::string(log, len);
            glDeleteShader(sh);
            return 0;
        }
        return sh;
    };

    GLuint vs = compile(GL_VERTEX_SHADER, vert);
    GLuint fs = vs ? compile(GL_FRAGMENT_SHADER, frag) : 0;
    if (vs && fs) {
        GLuint prog = glCreateProgram();
        glAttachShader(prog, vs);
        glAttachShader(prog, fs);
        glLinkProgram(prog);
        GLint ok = 0;
        glGetProgramiv(prog, GL_LINK_STATUS, &ok);
        if (!ok) {
            char log[1024];
            GLsizei len = 0;
            glGetProgramInfoLog(prog, sizeof(log), &len, log);
            result = "ERROR: program link failed: ";
            result += std::string(log, len);
        }
        glDeleteProgram(prog);
    }
    if (vs) glDeleteShader(vs);
    if (fs) glDeleteShader(fs);

    eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroyContext(dpy, ctx);
    eglDestroySurface(dpy, surf);
    eglTerminate(dpy);

    return env->NewStringUTF(result.c_str());
}