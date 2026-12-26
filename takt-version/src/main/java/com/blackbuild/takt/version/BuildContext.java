// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import java.util.List;
import java.util.Map;

record BuildContext(String head, String physicalBranch, String logicalBranch, Map<String, Git.Ref> refs,
                    PullRequestMerge pullRequestMerge) {
    BuildContext {
        refs = Map.copyOf(refs);
    }

    record PullRequestMerge(String id, List<String> testedTargetHistory) {
        PullRequestMerge {
            testedTargetHistory = List.copyOf(testedTargetHistory);
        }
    }
}
