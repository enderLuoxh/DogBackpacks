package cn.bigblackdog.backpacks.unified;

import cn.bigblackdog.backpacks.release.Release;

final class ApprovedPair {
    static boolean accepts(Release expected, Object actual, Unified self) throws Exception {
        if (!expected.client().equals(actual)) return false;
        var data = self.dataFolder().resolveSibling("craftengine").resolve("data").resolve("craftengine.cedata");
        return Release.matches(data, expected.cedata());
    }
}
