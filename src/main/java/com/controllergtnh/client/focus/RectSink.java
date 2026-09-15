package com.controllergtnh.client.focus;

/** Visitor for snap geometry. No candidate object is built for the render-frame scan. */
public interface RectSink {

    void accept(float x, float y, float width, float height);
}
