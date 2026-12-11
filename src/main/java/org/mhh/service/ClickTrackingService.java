package org.mhh.service;

/**
 * @auther:MHEsfandiari
 */


public interface ClickTrackingService {
    boolean trackIfCurrent(String code, RedirectCache.Target target);
    void trackClick(Long urlId);
}
