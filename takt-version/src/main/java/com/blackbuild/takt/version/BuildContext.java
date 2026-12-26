// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import java.util.Map;
import java.util.regex.Pattern;

record BuildContext(String head, String physicalBranch, String logicalBranch, Map<String, Ref> refs) {

    private static final Pattern MAINTENANCE_BRANCH = Pattern.compile("^release/(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.x$");

    BuildContext {
        refs = Map.copyOf(refs);
    }

    static boolean isLine(String branch, String primaryBranch) {
        return branch.equals(primaryBranch) || isMaintenanceBranch(branch);
    }

    static boolean isMaintenanceBranch(String branch) {
        return MAINTENANCE_BRANCH.matcher(branch).matches();
    }

    record Ref(String name, String tip) {
    }
}
