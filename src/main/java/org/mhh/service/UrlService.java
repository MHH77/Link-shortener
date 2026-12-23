package org.mhh.service;

import org.mhh.domain.Url;
import org.mhh.dto.CreateUrlRequest;
import org.mhh.dto.UpdateUrlRequest;


public interface UrlService {
    Url updateLocked(Url url, UpdateUrlRequest request);
    void deleteLocked(Url url);
    String rotateLocked(Url url);
    Url findOwnedLink(String shortCode, String token);

    Url lockOwnedLink(String shortCode, String token);

    String rotateToken(String shortCode, String token);

    record CreatedLink(Url url, String managementToken) {}

    CreatedLink createUrl(CreateUrlRequest request);

    CreatedLink createPersonal(CreateUrlRequest request);
    String resolve(String code, String agent, String password, boolean count);
    Url editPersonal(String code, org.mhh.dto.LinkPatch patch);

    Url findByShortCode(String shortCode);

    String getOriginalUrlAndTrackClick(String shortCode);

    String previewDestination(String shortCode);

    Url updateByShortCode(String shortCode, String managementToken, UpdateUrlRequest request);

    void deleteByShortCode(String shortCode, String managementToken);
}
