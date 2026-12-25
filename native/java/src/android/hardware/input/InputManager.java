package android.hardware.input;

import android.view.InputDevice;

/** No Android input devices: controllers reach games through OpenXR/VrApi (the stub returned null ids). */
public class InputManager {
    public InputManager() {}

    public InputDevice getInputDevice(int id) { return null; }
    public int[] getInputDeviceIds() { return new int[0]; }
}
