package com.controllergtnh.client.focus;

/** Allocation-free callback used while adapters enumerate focus nodes. */
public interface UiNodeSink {

    void accept(UiNode node);
}
