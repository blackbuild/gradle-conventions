// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.provider.ProviderFactory;

import java.util.HashMap;

import static com.blackbuild.takt.version.BuildContext.isLine;
import static com.blackbuild.takt.version.Git.HEADS;
import static com.blackbuild.takt.version.Git.gitLines;

final class CiBuildContext {

    private static final String MODE_PROPERTY = "takt.version.ci";
    private static final String REMOTES = "refs/remotes/";

    private CiBuildContext() {
    }

    static BuildContext resolve(Project project, String head, String primary, boolean exactTag) {
        ProviderFactory providers = project.getProviders();
        String mode = providers.gradleProperty(MODE_PROPERTY).getOrElse("auto");
        switch (mode) {
            case "off":
                return null;
            case "auto", "github":
                if (!"true".equals(environment(providers, "GITHUB_ACTIONS"))) {
                    if (mode.equals("auto")) {
                        return null;
                    }
                    throw invalid("requires GITHUB_ACTIONS=true for explicit github mode.");
                }
                break;
            default:
                throw new GradleException(MODE_PROPERTY + " must be off, auto, or github.");
        }

        if (!"push".equals(environment(providers, "GITHUB_EVENT_NAME"))) {
            throw invalid("requires GITHUB_EVENT_NAME=push. Other GitHub events are unsupported.");
        }
        String ref = environment(providers, "GITHUB_REF");
        if (ref == null || !ref.startsWith(HEADS)) {
            throw invalid("requires GITHUB_REF=refs/heads/<branch> for a branch push.");
        }
        String branch = ref.substring(HEADS.length());
        if (!Git.isLiteralBranch(project, branch)) {
            throw invalid("GITHUB_REF must name a literal branch.");
        }
        if (!branch.equals(environment(providers, "GITHUB_REF_NAME"))) {
            throw invalid("GITHUB_REF_NAME must match the branch in GITHUB_REF.");
        }
        if (!head.equals(environment(providers, "GITHUB_SHA"))) {
            throw invalid("GITHUB_SHA must match the full checkout HEAD SHA.");
        }

        String physical = Git.namedCheckout(project, true);
        if (physical != null && !physical.equals(branch)) {
            throw invalid("branch '" + branch + "' conflicts with checked-out branch '" + physical + "'.");
        }
        String assertion = providers.gradleProperty("referenceBranch").getOrNull();
        if (assertion != null && !assertion.equals(branch)) {
            throw invalid("referenceBranch must match the GitHub branch '" + branch + "'.");
        }

        boolean needsFork = !exactTag && !isLine(branch, primary);
        var refs = new HashMap<String, BuildContext.Ref>();
        boolean hasTracking = false;
        for (String row : gitLines(project, "for-each-ref", "--format=%(refname)%09%(symref)%09%(objecttype)%09%(objectname)",
            HEADS, REMOTES)) {
            String[] fields = row.split("\t", -1);
            String name = fields[0];
            boolean local = name.startsWith(HEADS);
            int branchStart = local ? HEADS.length() : name.indexOf('/', REMOTES.length()) + 1;
            if (branchStart == 0 || !fields[1].isEmpty()) {
                continue;
            }
            String line = name.substring(branchStart);
            if (!line.equals(branch) && !(needsFork && isLine(line, primary))) {
                continue;
            }
            if (!fields[2].equals("commit")) {
                throw invalid("ref '" + name + "' must point directly to a commit.");
            }
            var candidate = new BuildContext.Ref(name, fields[3]);
            BuildContext.Ref previous = refs.putIfAbsent(line, candidate);
            if (previous != null && !previous.tip().equals(candidate.tip())) {
                throw invalid("conflicting ref tips for branch '" + line + "'.");
            }
            if (!local && line.equals(branch)) {
                hasTracking = true;
            }
        }

        if (physical == null) {
            if (!hasTracking) {
                throw invalid("no direct remote-tracking ref for branch '" + branch + "'.");
            }
            BuildContext.Ref line = refs.get(branch);
            if (!gitLines(project, "rev-list", "--first-parent", line.tip()).contains(head)) {
                throw invalid("HEAD is not on the first-parent history of the tracking ref for branch '" + branch + "'.");
            }
        } else {
            BuildContext.Ref checkedOut = refs.get(branch);
            if (checkedOut == null || !checkedOut.name().equals(ref) || !checkedOut.tip().equals(head)) {
                throw invalid("checked-out branch must be a direct local branch at HEAD.");
            }
        }
        if (needsFork && !refs.containsKey(primary)) {
            throw invalid("no direct lifecycle ref for primary branch '" + primary + "'.");
        }
        return new BuildContext(head, physical, branch, refs);
    }

    private static String environment(ProviderFactory providers, String name) {
        return providers.environmentVariable(name).getOrNull();
    }

    private static GradleException invalid(String message) {
        return new GradleException("GitHub build context: " + message);
    }
}
