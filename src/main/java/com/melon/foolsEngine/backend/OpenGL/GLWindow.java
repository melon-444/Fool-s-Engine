// foolsEngine - A custom 3D game engine in Java
// Copyright (C) 2026  melon_444
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.
package com.melon.foolsEngine.backend.OpenGL;

import com.melon.foolsEngine.api.rendering.render.GraphicsContext;
import com.melon.foolsEngine.api.windows.Window;
import com.melon.foolsEngine.api.util.CursorMode;
import java.nio.DoubleBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.system.MemoryStack;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.glViewport;
import static org.lwjgl.system.MemoryUtil.NULL;

class GLWindow implements Window, GraphicsContext {

    private final long id;
    private final List<Window> children = new ArrayList<>();
    private Window parent = null;
    private String title = "";
    private boolean isFullScreen = false;
    private boolean resizeable = true;
    private boolean isVisible = false;
    private int width = 0;
    private int height = 0;
    private CursorMode cursorMode = CursorMode.NORMAL;


    public void setIntervalMode(int intervalMode) {
        this.intervalMode = intervalMode;
    }

    private int intervalMode = 0;

    public GLWindow(long id,String title,int intervalMode,boolean resizeable,boolean isFullScreen,boolean isVisible,int width,int height) {
        this.id = id;
        this.title = title;
        this.intervalMode = intervalMode;
        this.resizeable = resizeable;
        this.width = width;
        this.height = height;
        this.isFullScreen = isFullScreen;
        this.isVisible = isVisible;
        if(isVisible) show();
        else hide();
        setResizable(resizeable);
        setSize(width, height);
        setFullscreen(isFullScreen);
    }

    @Override
    public long getID() {
        return id;
    }

    @Override
    public String getTitle() {
        return title;
    }

    @Override
    public void setTitle(String title) {
        glfwSetWindowTitle(id, title);
        this.title = title;
    }

    @Override
    public void destroy(boolean recursive) {
        glfwDestroyWindow(id);
        if(recursive)
            for(Window window : children) {
                window.destroy(true);
            }
        if(parent != null)
            parent.getChildren().remove(this);
    }

    @Override
    public void show() {
        glfwShowWindow(id);
        this.isVisible = true;
    }

    @Override
    public void hide() {
        glfwHideWindow(id);
        this.isVisible = false;
    }

    @Override
    public boolean isVisible() {
        return isVisible;
    }

    @Override
    public boolean isResizable() {
        return resizeable;
    }

    @Override
    public void setResizable(boolean resizable) {
        this.resizeable = resizable;
    }

    @Override
    public boolean isFullscreen() {
        return isFullScreen;
    }

    @Override
    public void setFullscreen(boolean fullscreen) {
        if(fullscreen){
            long monitor = glfwGetPrimaryMonitor();
            GLFWVidMode vidMode = glfwGetVideoMode(monitor);
            if (vidMode != null) {
                //setSize(vidMode.width(), vidMode.height());
                setSize(vidMode.width(), vidMode.height());
                glfwSetWindowMonitor(id, monitor, 0, 0, vidMode.width(), vidMode.height(), vidMode.refreshRate());
                isFullScreen = true;
                return;
            }
            throw new RuntimeException("Monitor don't have a usable video mode.");
        }
        else
            {
                setSize(width, height);
                glfwSetWindowMonitor(id, NULL, 100, 100, width, height, GLFW_DONT_CARE);
                isFullScreen = false;
            }

    }

    @Override
    public void setSize(int width, int height) {
        if(!resizeable)
            return;
        this.width = width;
        this.height = height;
        glfwSetWindowSize(id, width, height);
        glViewport(0, 0, width, height);
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public void makeCurrent() {
        glfwMakeContextCurrent(id);
    }

    @Override
    public void releaseCurrent() {
        glfwMakeContextCurrent(0);
    }

    @Override
    public void swapBuffers() {
        glfwSwapBuffers(id);
    }

    @Override
    public void pollEvents() {
        glfwPollEvents();
    }

    @Override
    public PointerState getPointerState() {
        boolean primaryDown = glfwGetMouseButton(id, GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
        if (cursorMode == CursorMode.DISABLED ||
                glfwGetWindowAttrib(id, GLFW_FOCUSED) != GLFW_TRUE ||
                glfwGetWindowAttrib(id, GLFW_HOVERED) != GLFW_TRUE) {
            return new PointerState(0, 0, primaryDown, false);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            DoubleBuffer x = stack.mallocDouble(1);
            DoubleBuffer y = stack.mallocDouble(1);
            IntBuffer width = stack.mallocInt(1);
            IntBuffer height = stack.mallocInt(1);
            IntBuffer framebufferWidth = stack.mallocInt(1);
            IntBuffer framebufferHeight = stack.mallocInt(1);
            glfwGetCursorPos(id, x, y);
            glfwGetWindowSize(id, width, height);
            glfwGetFramebufferSize(id, framebufferWidth, framebufferHeight);
            if (width.get(0) <= 0 || height.get(0) <= 0 ||
                    framebufferWidth.get(0) <= 0 || framebufferHeight.get(0) <= 0) {
                return new PointerState(0, 0, primaryDown, false);
            }
            return new PointerState((float) (x.get(0) * framebufferWidth.get(0) / width.get(0)),
                    (float) (y.get(0) * framebufferHeight.get(0) / height.get(0)), primaryDown, true);
        }
    }

    @Override
    public void update() {
        glfwMakeContextCurrent(id);
        glfwSwapInterval(intervalMode);
        glfwSwapBuffers(this.id);
        glfwPollEvents();
    }

    @Override
    public Window getParent() {
        return parent;
    }

    @Override
    public void setParent(Window parent) {
        this.parent = parent;
        if(this.parent != null && !this.parent.getChildren().contains(this))
            parent.addChild(this);
    }

    @Override
    public void removeParent() {
        this.parent.removeChild(this);
        this.parent = null;
    }

    @Override
    public List<Window> getChildren() {
        return children;
    }

    @Override
    public void addChild(Window child) {
        children.add(child);
        child.setParent(this);
    }

    @Override
    public void removeChild(Window child) {
        children.remove(child);
        child.setParent(null);
    }

    @Override
    public boolean shouldClose() {
        return glfwWindowShouldClose(id);
    }

    @Override
    public long nativeHandle() {
        return id;
    }

    @Override
    public void setCursorMode(CursorMode mode) {
        this.cursorMode = mode;
        ImGuiHelper.setWantCaptureMouse(mode != CursorMode.DISABLED);
        int glfwMode = switch (mode) {
            case NORMAL -> GLFW_CURSOR_NORMAL;
            case HIDDEN -> GLFW_CURSOR_HIDDEN;
            case DISABLED -> GLFW_CURSOR_DISABLED;
        };
        glfwSetInputMode(id, GLFW_CURSOR, glfwMode);
    }

    @Override
    public CursorMode getCursorMode() {
        return cursorMode;
    }
}
