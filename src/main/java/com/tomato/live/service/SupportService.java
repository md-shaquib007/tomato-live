package com.tomato.live.service;

import com.tomato.live.dto.SupportDtos.SupportAskRequest;
import com.tomato.live.dto.SupportDtos.SupportAskResponse;
import com.tomato.live.security.AuthenticatedUser;

public interface SupportService {
    SupportAskResponse ask(SupportAskRequest request, AuthenticatedUser caller);
}
