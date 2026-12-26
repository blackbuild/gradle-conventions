// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import java.util.Map;

record OrdinaryBuildContext(String head, String physicalBranch, String logicalBranch, Map<String, Git.Ref> refs) {
    OrdinaryBuildContext {
        refs = Map.copyOf(refs);
    }
}
