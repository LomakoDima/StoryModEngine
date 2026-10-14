package com.dimalab.storymodengine.client.gpu;

public final class GpuShaderException extends RuntimeException {

    private final String program;

    public GpuShaderException(String program, String message) {
        super(program + ": " + message);
        this.program = program;
    }

    public String program() {
        return program;
    }
}
