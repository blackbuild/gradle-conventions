// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import org.gradle.api.GradleException;

import java.math.BigInteger;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Interprets protected refs on one evaluated first-parent path. */
final class VersionHistory {
    private static final String NUMBER = "(0|[1-9][0-9]*)";
    private static final String CORE = NUMBER + "\\." + NUMBER + "\\." + NUMBER;
    private static final Pattern RELEASE = Pattern.compile("v" + CORE + "(?:-(m|rc)\\." + NUMBER + ")?");
    private static final Pattern ANCHOR = Pattern.compile("stage/" + CORE + "/(bump|milestone|candidate|cut)");
    private static final Pattern MAINTENANCE_BRANCH = Pattern.compile("release/" + NUMBER + "\\." + NUMBER + "\\.x");
    static final String POLICY_TAG = "version-policy/1";
    private static final List<Kind> ANCHOR_ORDER = List.of(Kind.BUMP, Kind.MILESTONE, Kind.CANDIDATE, Kind.CUT);
    private static final List<Kind> EXACT_PRECEDENCE = List.of(Kind.FINAL, Kind.RELEASE_CANDIDATE, Kind.RELEASE_MILESTONE);
    private static final State INITIAL = new State(new Core(BigInteger.ZERO, BigInteger.ONE, BigInteger.ZERO), Stage.DEV, -1);

    private final NavigableMap<Integer, Events> events = new TreeMap<>();
    private final int tip;
    private final int cutover;
    private final List<GitTag> localTags;
    private final String head;
    private final String exactRelease;
    private final String primaryBranch;

    static boolean isLine(String branch, String primaryBranch) {
        return branch.equals(primaryBranch) || isMaintenanceBranch(branch);
    }

    static boolean isMaintenanceBranch(String branch) {
        return MAINTENANCE_BRANCH.matcher(branch).matches();
    }

    VersionHistory(List<String> firstParents, List<GitTag> tags, String primaryBranch) {
        this.primaryBranch = primaryBranch;
        tip = firstParents.size() - 1;
        head = firstParents.get(0);
        localTags = tags;
        Map<String, Integer> positions = new HashMap<>();
        for (int i = 0; i <= tip; i++) {
            positions.put(firstParents.get(i), tip - i);
        }
        cutover = tags.stream()
            .filter(tag -> tag.name().equals(POLICY_TAG))
            .mapToInt(tag -> positions.getOrDefault(tag.commit(), -1))
            .findFirst().orElse(-1);
        for (GitTag tag : tags) {
            if (cutover >= 0 && tag.commit() == null) {
                throw invalid(tag.name(), "must peel to a commit");
            }
            Integer position = positions.get(tag.commit());
            if (position == null || position < cutover) {
                continue;
            }
            if (tag.name().equals(POLICY_TAG)) {
                requireAnnotation(tag);
            } else {
                events.computeIfAbsent(position, ignored -> new Events()).add(parse(tag));
            }
        }
        if (cutover >= 0) {
            validateCutoverAnchor();
        }
        validatePrereleaseHistory();
        exactRelease = selectExactRelease();
    }

    private void validateCutoverAnchor() {
        Events atCutover = events.get(cutover);
        List<VersionTag> anchors = atCutover == null ? List.of() : atCutover.orderedAnchors();
        if (anchors.size() != 1 || (anchors.get(0).kind() != Kind.BUMP && anchors.get(0).kind() != Kind.CUT)) {
            throw invalid(POLICY_TAG, "requires exactly one co-located stage/X.Y.Z/bump or stage/X.Y.Z/cut anchor");
        }
    }

    private void validatePrereleaseHistory() {
        Map<Core, Integer> milestoneAnchors = new HashMap<>();
        Map<Core, Integer> candidateAnchors = new HashMap<>();
        for (var entry : events.entrySet()) {
            int position = entry.getKey();
            Events event = entry.getValue();
            Core core = event.core();
            if (event.tags.containsKey(Kind.MILESTONE)) {
                milestoneAnchors.put(core, position);
            }
            VersionTag candidate = event.tags.get(Kind.CANDIDATE);
            if (candidate != null && candidateAnchors.putIfAbsent(core, position) != null) {
                throw invalid(candidate.name(), "cannot reset the candidate distance because the candidate cycle is already anchored");
            }
            if (event.tags.containsKey(Kind.CUT)) {
                candidateAnchors.putIfAbsent(core, position);
            }
            checkPrereleaseDistance(event.tags.get(Kind.RELEASE_MILESTONE), milestoneAnchors.get(core), position, "m");
            checkPrereleaseDistance(event.tags.get(Kind.RELEASE_CANDIDATE), candidateAnchors.get(core), position, "rc");
            if (event.tags.containsKey(Kind.FINAL)) {
                // A final implicitly anchors the next patch's maintenance candidate cycle.
                candidateAnchors.putIfAbsent(core.next(true), position);
            }
        }
    }

    private void checkPrereleaseDistance(VersionTag tag, Integer anchor, int position, String stage) {
        if (tag == null) {
            return;
        }
        if (anchor == null) {
            if (cutover >= 0) {
                throw invalid(tag.name(), "has no applicable " + stage + " anchor at or after '" + POLICY_TAG + "'");
            }
            return;
        }
        String expected = "v" + tag.core() + "-" + stage + "." + (position - anchor);
        if (!tag.name().equals(expected)) {
            throw invalid(tag.name(), "does not match its first-parent stage distance; expected '" + expected + "'");
        }
    }

    static boolean reserved(String name) {
        return name.startsWith("stage/") || name.startsWith("version-policy/")
            || (name.length() >= 2 && name.charAt(0) == 'v' && name.charAt(1) >= '0' && name.charAt(1) <= '9');
    }

    boolean hasExactRelease() {
        return exactRelease != null;
    }

    String buildVersion(String branch, String head) {
        if (branch == null) {
            if (hasExactRelease()) {
                validateBranchIndependentTransitions();
                return exactRelease;
            }
            throw new GradleException("Cannot calculate project version from a detached HEAD. "
                + "Set referenceBranch to a local branch whose first-parent history contains HEAD.");
        }
        State state = branchState(branch, !hasExactRelease());
        if (hasExactRelease()) {
            return exactRelease;
        }
        int distance = tip - state.anchor();
        return switch (state.stage()) {
            case DEV -> state.core() + "-dev." + distance + "+" + head;
            case MILESTONE -> qualityVersion(state);
            case CANDIDATE -> qualityVersion(state);
        };
    }

    ReleaseProposal releaseProposal(String line, String request) {
        State state = branchState(line, true, FinalAtHead.KEEP_CORE);
        String proposal = switch (request) {
            case "final" -> state.core().toString();
            case "milestone" -> qualityVersion(state, Stage.MILESTONE, request);
            case "candidate" -> qualityVersion(state, Stage.CANDIDATE, request);
            default -> throw new GradleException("Invalid version.stage '" + request
                + "'. Use final, milestone, or candidate.");
        };

        String proposedTag = "v" + proposal;
        if (localTag(proposedTag) != null) {
            throw new GradleException("Local tag '" + proposedTag + "' already exists for the proposed version.");
        }
        Events atHead = events.get(tip);
        if (atHead != null) {
            atHead.requireCompatibleCore(proposedTag, state.core());
        }
        return new ReleaseProposal(proposal, request.equals("final") ? missingRcEvidence(line, state) : null);
    }

    private String missingRcEvidence(String line, State state) {
        if (state.stage() != Stage.CANDIDATE) {
            return "Final release on '" + line + "' requires the active candidate stage and its annotated RC tag at HEAD.";
        }
        String expectedTag = "v" + qualityVersion(state);
        GitTag evidence = localTag(expectedTag);
        if (evidence == null || !evidence.annotated() || !head.equals(evidence.commit())) {
            return "Final release on '" + line + "' requires annotated tag '" + expectedTag + "' pointing to HEAD.";
        }
        return null;
    }

    private GitTag localTag(String name) {
        return localTags.stream().filter(tag -> tag.name().equals(name)).findFirst().orElse(null);
    }

    private String qualityVersion(State state, Stage expected, String request) {
        if (state.stage() != expected) {
            throw new GradleException("Cannot propose a " + request + " release in the active "
                + state.stage().name().toLowerCase(Locale.ROOT) + " stage.");
        }
        return qualityVersion(state);
    }

    private String qualityVersion(State state) {
        String suffix = state.stage() == Stage.MILESTONE ? "-m." : "-rc.";
        return state.core() + suffix + (tip - state.anchor());
    }

    private String selectExactRelease() {
        Events atHead = events.get(tip);
        if (atHead == null) {
            return null;
        }
        return EXACT_PRECEDENCE.stream().map(atHead.tags::get).filter(Objects::nonNull)
            .map(tag -> tag.name().substring(1)).findFirst().orElse(null);
    }

    private void validateBranchIndependentTransitions() {
        State state = INITIAL;
        for (var entry : events.entrySet()) {
            int position = entry.getKey();
            Events event = entry.getValue();
            for (VersionTag anchor : event.orderedAnchors()) {
                // A cut may keep its core on maintenance. Take that lower bound without guessing ownership.
                state = transition(state, anchor, position, false);
            }
            VersionTag finalTag = event.tags.get(Kind.FINAL);
            if (finalTag != null) {
                validateFinalCore(state, finalTag);
                // Only maintenance can reach the lower bound, where it starts in candidate.
                state = new State(finalTag.core().next(true), Stage.CANDIDATE, position);
            }
        }
    }

    String inheritedCore(VersionHistory fork, String line) {
        State forkState = fork.branchState(line, true);
        State state = forkState;
        boolean maintenance = !line.equals(primaryBranch);
        for (var entry : events.tailMap(fork.tip, false).entrySet()) {
            state = advanceLine(state, entry.getKey(), entry.getValue(), maintenance, false);
        }
        return forkState.core().toString();
    }

    String pullRequestCore(VersionHistory testedTarget, String line, String physicalBranch) {
        if (events.containsKey(tip) && physicalBranch != null && isLine(physicalBranch, primaryBranch)) {
            // Validate tags on a named lifecycle checkout using that line's rules.
            branchState(physicalBranch, false);
        } else if (hasExactRelease()) {
            validateBranchIndependentTransitions();
        } else {
            return inheritedCore(testedTarget, line);
        }
        return testedTarget.branchState(line, true).core().toString();
    }

    private State branchState(String line, boolean requireAnchor) {
        return branchState(line, requireAnchor, FinalAtHead.ADVANCE_CORE);
    }

    private State branchState(String line, boolean requireAnchor, FinalAtHead finalAtHead) {
        boolean primary = line.equals(primaryBranch);
        State state = INITIAL;
        boolean ownLine = primary;
        for (var entry : events.entrySet()) {
            int position = entry.getKey();
            Events event = entry.getValue();
            boolean matchingLine = primary || line.equals(event.core().line());
            if (!matchingLine && (ownLine || position == tip)) {
                throw invalid(event.first.name(), "does not match release line '" + line + "'");
            }

            // Inherited commits use the primary lifecycle until the matching handoff.
            ownLine |= matchingLine && event.establishesLine();
            boolean keepFinalCore = position == tip && finalAtHead == FinalAtHead.KEEP_CORE;
            state = advanceLine(state, position, event, ownLine && !primary, keepFinalCore);
        }
        if (requireAnchor && !ownLine) {
            throw new GradleException("Release line '" + line + "' has no matching cut anchor or final tag on its first-parent history.");
        }
        return state;
    }

    private State advanceLine(State state, int position, Events event, boolean maintenance, boolean keepFinalCore) {
        for (VersionTag anchor : event.orderedAnchors()) {
            state = transition(state, anchor, position, !maintenance);
        }
        VersionTag finalTag = event.tags.get(Kind.FINAL);
        if (finalTag != null && (maintenance || !event.tags.containsKey(Kind.CUT))) {
            validateFinalCore(state, finalTag);
            if (keepFinalCore) {
                // A final at HEAD closes this core. Its successor is proposed from a descendant.
                return finalTag.core().equals(state.core()) ? state
                    : new State(finalTag.core(), Stage.DEV, position);
            }
            return new State(finalTag.core().next(maintenance),
                maintenance ? Stage.CANDIDATE : Stage.DEV, position);
        }
        return state;
    }

    private void validateFinalCore(State state, VersionTag finalTag) {
        if (finalTag.core().compareTo(state.core()) < 0) {
            throw invalid(finalTag.name(), "moves the active core backward from " + state.core());
        }
    }

    private State transition(State state, VersionTag tag, int position, boolean advanceCoreAtCut) {
        // The cutover's sole anchor sets the initial core without inheriting state.
        int comparison = position == cutover ? 1 : tag.core().compareTo(state.core());
        if (comparison < 0 || (tag.kind() == Kind.BUMP && comparison == 0)) {
            throw invalid(tag.name(), "must not move the active core backward or bump to the same core (" + state.core() + ")");
        }
        return switch (tag.kind()) {
            case BUMP -> new State(tag.core(), Stage.DEV, position);
            case MILESTONE -> {
                if (comparison == 0 && state.stage() == Stage.CANDIDATE) {
                    throw invalid(tag.name(), "moves the quality stage backward from candidate");
                }
                yield new State(tag.core(), Stage.MILESTONE, position);
            }
            case CANDIDATE -> new State(tag.core(), Stage.CANDIDATE, position);
            case CUT -> {
                if (advanceCoreAtCut) {
                    yield new State(tag.core().next(false), Stage.DEV, position);
                }
                if (comparison == 0 && state.stage() == Stage.CANDIDATE) {
                    yield state;
                }
                yield new State(tag.core(), Stage.CANDIDATE, position);
            }
            default -> throw new IllegalStateException("Expected a stage anchor");
        };
    }

    private static VersionTag parse(GitTag tag) {
        String name = tag.name();
        Matcher anchor = ANCHOR.matcher(name);
        if (anchor.matches()) {
            requireAnnotation(tag);
            Kind kind = switch (anchor.group(4)) {
                case "bump" -> Kind.BUMP;
                case "milestone" -> Kind.MILESTONE;
                case "candidate" -> Kind.CANDIDATE;
                case "cut" -> Kind.CUT;
                default -> throw new IllegalStateException("Unexpected stage");
            };
            return new VersionTag(name, Core.parse(anchor), kind);
        }
        Matcher release = RELEASE.matcher(name);
        if (release.matches()) {
            requireAnnotation(tag);
            String stage = release.group(4);
            Kind kind = stage == null ? Kind.FINAL : stage.equals("rc") ? Kind.RELEASE_CANDIDATE : Kind.RELEASE_MILESTONE;
            return new VersionTag(name, Core.parse(release), kind);
        }
        throw invalid(name, "malformed name in a reserved version namespace");
    }

    private static void requireAnnotation(GitTag tag) {
        if (!tag.annotated()) {
            throw invalid(tag.name(), "must be annotated");
        }
    }

    private static GradleException invalid(String name, String rule) {
        return new GradleException("Tag '" + name + "' " + rule + ".");
    }

    record GitTag(String name, String commit, boolean annotated) {}

    record ReleaseProposal(String version, String missingRcEvidence) {
        String checkedVersion(BooleanSupplier requireRc, BooleanSupplier dirty) {
            if (dirty.getAsBoolean()) {
                throw new GradleException("Cannot propose a release version from a dirty Git worktree. "
                    + "Restore a clean worktree before running local release preflight.");
            }
            if (missingRcEvidence != null && requireRc.getAsBoolean()) {
                throw new GradleException(missingRcEvidence);
            }
            return version;
        }
    }

    private enum FinalAtHead { KEEP_CORE, ADVANCE_CORE }

    private enum Stage { DEV, MILESTONE, CANDIDATE }

    private enum Kind { BUMP, MILESTONE, CANDIDATE, CUT, RELEASE_MILESTONE, RELEASE_CANDIDATE, FINAL }

    private record VersionTag(String name, Core core, Kind kind) {}

    private record State(Core core, Stage stage, int anchor) {}

    private record Core(BigInteger major, BigInteger minor, BigInteger patch) implements Comparable<Core> {
        static Core parse(Matcher matcher) {
            return new Core(new BigInteger(matcher.group(1)), new BigInteger(matcher.group(2)), new BigInteger(matcher.group(3)));
        }

        @Override
        public int compareTo(Core other) {
            int byMajor = major.compareTo(other.major);
            if (byMajor != 0) {
                return byMajor;
            }
            int byMinor = minor.compareTo(other.minor);
            return byMinor != 0 ? byMinor : patch.compareTo(other.patch);
        }

        Core next(boolean maintenance) {
            return maintenance ? new Core(major, minor, patch.add(BigInteger.ONE))
                : new Core(major, minor.add(BigInteger.ONE), BigInteger.ZERO);
        }

        String line() {
            return "release/" + major + "." + minor + ".x";
        }

        @Override
        public String toString() {
            return major + "." + minor + "." + patch;
        }
    }

    private static final class Events {
        private VersionTag first;
        private final Map<Kind, VersionTag> tags = new EnumMap<>(Kind.class);

        Core core() {
            return first.core();
        }

        boolean establishesLine() {
            return tags.containsKey(Kind.FINAL) || tags.containsKey(Kind.CUT);
        }

        List<VersionTag> orderedAnchors() {
            return ANCHOR_ORDER.stream().map(tags::get).filter(Objects::nonNull).toList();
        }

        void requireCompatibleCore(String name, Core proposedCore) {
            if (first != null && !core().equals(proposedCore)) {
                throw invalid(name, "conflicts with tag '" + first.name() + "' for a different core on the same commit");
            }
        }

        void add(VersionTag tag) {
            requireCompatibleCore(tag.name(), tag.core());
            if (first == null) {
                first = tag;
            }
            VersionTag previous = tags.putIfAbsent(tag.kind(), tag);
            if (previous != null) {
                throw invalid(tag.name(), "conflicts with tag '" + previous.name() + "' for the same release stage");
            }
        }
    }
}
