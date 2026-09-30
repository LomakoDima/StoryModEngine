package com.dimalab.storymodengine.common.cinematic.track;

import com.dimalab.storymodengine.common.cinematic.binding.LookAt;
import com.dimalab.storymodengine.common.cinematic.state.CameraState;

public interface CameraSource extends Track<CameraState> {

    LookAt lookAt();
}
