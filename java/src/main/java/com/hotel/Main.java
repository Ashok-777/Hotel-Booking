package com.hotel;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/**
 * Browser entry point. TeaVM compiles this class (and everything it uses) to JavaScript.
 * It exposes one function to the page: {@code window.HotelJava.call(method, jsonArgs)}.
 */
public final class Main {
    private Main() {
    }

    @JSFunctor
    public interface Handler extends JSObject {
        String call(String method, String argsJson);
    }

    @JSBody(params = {"handler"}, script = "window.HotelJava = { ready: true, call: function (m, a) { return handler(m, a); } };")
    private static native void expose(Handler handler);

    public static void main(String[] args) {
        final Api api = new Api();
        expose(new Handler() {
            @Override
            public String call(String method, String argsJson) {
                return api.call(method, argsJson);
            }
        });
    }
}
