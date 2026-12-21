package com.tomato.live.service;

import com.tomato.live.dto.EvalDtos.CreateEvalActorsRequest;
import com.tomato.live.dto.EvalDtos.CreateEvalActorsResponse;

public interface EvalActorService {
    CreateEvalActorsResponse createActors(CreateEvalActorsRequest request);
}
