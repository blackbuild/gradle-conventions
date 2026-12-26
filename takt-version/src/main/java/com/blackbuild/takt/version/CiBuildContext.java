// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.provider.ProviderFactory;

import java.util.HashMap;
import java.util.List;
import java.util.regex.Pattern;

import static com.blackbuild.takt.version.Git.HEADS;
import static com.blackbuild.takt.version.Git.git;
import static com.blackbuild.takt.version.Git.gitLines;
import static com.blackbuild.takt.version.VersionHistory.isLine;

final class CiBuildContext {

    private static final String MODE_PROPERTY = "takt.version.ci";
    private static final String REMOTES = "refs/remotes/";
    private static final Pattern PULL_REQUEST_MERGE_REF = Pattern.compile("refs/pull/([1-9][0-9]*)/merge");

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

        return resolveGitHub(project, providers, head, primary, exactTag);
    }

    private static BuildContext resolveGitHub(Project project, ProviderFactory providers, String head, String primary,
                                              boolean exactTag) {
        String event = environment(providers, "GITHUB_EVENT_NAME");
        boolean pullRequest = "pull_request".equals(event);
        if (!pullRequest && !"push".equals(event)) {
            throw invalid("requires GITHUB_EVENT_NAME=push or pull_request. Other GitHub events are unsupported.");
        }
        String ref = environment(providers, "GITHUB_REF");
        String branch;
        String requestId = null;
        if (pullRequest) {
            var mergeRef = PULL_REQUEST_MERGE_REF.matcher(ref == null ? "" : ref);
            if (!mergeRef.matches()) {
                throw invalid("requires GITHUB_REF=refs/pull/<id>/merge with a positive decimal ID without leading zeros.");
            }
            requestId = mergeRef.group(1);
            branch = literalPullRequestBranch(project, providers, "GITHUB_BASE_REF");
            literalPullRequestBranch(project, providers, "GITHUB_HEAD_REF");
            if (!isLine(branch, primary)) {
                throw invalid("pull_request target '" + branch + "' must be the primary branch or a maintenance branch.");
            }
        } else {
            branch = pushBranch(project, providers, ref);
        }
        if (!head.equals(environment(providers, "GITHUB_SHA"))) {
            throw invalid("GITHUB_SHA must match the full checkout HEAD SHA.");
        }

        String physical = Git.namedCheckout(project, true);
        if (!pullRequest && physical != null && !physical.equals(branch)) {
            throw invalid("branch '" + branch + "' conflicts with checked-out branch '" + physical + "'.");
        }
        String assertion = providers.gradleProperty("referenceBranch").getOrNull();
        if (assertion != null && !assertion.equals(branch)) {
            String branchType = pullRequest ? "pull_request target" : "branch";
            throw invalid("referenceBranch must match the GitHub " + branchType + " '" + branch + "'.");
        }

        boolean needsFork = !pullRequest && !exactTag && !isLine(branch, primary);
        var refs = new HashMap<String, Git.Ref>();
        boolean hasTracking = false;
        for (Git.Ref candidate : Git.refs(project, HEADS, REMOTES)) {
            String name = candidate.name();
            boolean local = name.startsWith(HEADS);
            int branchStart = local ? HEADS.length() : name.indexOf('/', REMOTES.length()) + 1;
            if (branchStart == 0 || candidate.symbolic()) {
                continue;
            }
            String line = name.substring(branchStart);
            if (!line.equals(branch) && !(needsFork && isLine(line, primary))) {
                continue;
            }
            if (!candidate.pointsToCommit()) {
                throw invalid("ref '" + name + "' must point directly to a commit.");
            }
            Git.Ref previous = refs.putIfAbsent(line, candidate);
            if (previous != null && !previous.tip().equals(candidate.tip())) {
                throw invalid("conflicting ref tips for branch '" + line + "'.");
            }
            if (!local && line.equals(branch)) {
                hasTracking = true;
            }
        }

        BuildContext.PullRequestMerge merge = null;
        if (pullRequest || physical == null) {
            if (!hasTracking) {
                throw invalid("no direct remote-tracking ref for branch '" + branch + "'.");
            }
            Git.Ref line = refs.get(branch);
            var trackingHistory = gitLines(project, "rev-list", "--first-parent", line.tip());
            if (pullRequest) {
                merge = validatePullRequestMerge(project, head, branch, requestId, trackingHistory);
            } else if (!trackingHistory.contains(head)) {
                throw invalid("HEAD is not on the first-parent history of the tracking ref for branch '" + branch + "'.");
            }
        } else {
            Git.Ref checkedOut = refs.get(branch);
            if (checkedOut == null || !checkedOut.name().equals(ref) || !checkedOut.tip().equals(head)) {
                throw invalid("checked-out branch must be a direct local branch at HEAD.");
            }
        }
        if (needsFork && !refs.containsKey(primary)) {
            throw invalid("no direct lifecycle ref for primary branch '" + primary + "'.");
        }
        return new BuildContext(head, physical, branch, refs, merge);
    }

    private static BuildContext.PullRequestMerge validatePullRequestMerge(Project project, String head, String branch,
                                                                           String requestId, List<String> trackingHistory) {
        String[] commitAndParents = git(project, "rev-list", "--parents", "--max-count=1", head).split(" ");
        if (commitAndParents.length != 3) {
            throw invalid("pull_request checkout HEAD must be a merge commit with exactly two parents.");
        }
        int testedTargetIndex = trackingHistory.indexOf(commitAndParents[1]);
        if (testedTargetIndex < 0) {
            throw invalid("the merge's first parent is not on the first-parent history of the tracking ref "
                + "for target '" + branch + "'.");
        }
        return new BuildContext.PullRequestMerge(requestId, trackingHistory.subList(testedTargetIndex, trackingHistory.size()));
    }

    private static String pushBranch(Project project, ProviderFactory providers, String ref) {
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
        return branch;
    }

    private static String literalPullRequestBranch(Project project, ProviderFactory providers, String name) {
        String branch = environment(providers, name);
        if (branch == null || !Git.isLiteralBranch(project, branch)) {
            throw invalid(name + " must name a literal branch for pull_request.");
        }
        return branch;
    }

    private static String environment(ProviderFactory providers, String name) {
        return providers.environmentVariable(name).getOrNull();
    }

    private static GradleException invalid(String message) {
        return new GradleException("GitHub build context: " + message);
    }
}
