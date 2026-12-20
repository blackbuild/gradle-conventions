# Pull requests

## Review order

The usual order is to implement and validate the change, complete independent multi-axis review, then open the PR.
The review covers Standards and Spec. Include Simplicity under the [local review policy](simplicity-reviews.md#scope).

With explicit delivery authorization, an early draft PR may be opened before independent review is complete. Before
opening a PR as ready or marking a draft ready, complete the required independent review of the proposed head against
its exact comparison base, reconcile the findings, and record the review receipt.

After any change that materially affects a review axis, rerun that axis on the new head and update the receipt.
This also applies after a PR is already ready, including changes made in response to external review. For any axis
whose prior evidence still applies, record why.

## Delivery record

Before opening a PR, record the base commit, final commit, validation, tracker impact, and external conditions. The PR body summarizes observable changes, TestKit/fixture evidence, compatibility assumptions, and the remaining release or rollout condition.

Use `Closes #n` only when merge fulfills every accepted criterion and leaves no human authorization, external evidence, release, or rollout condition. Use `Related: #n` for partial or prerequisite work. A draft PR is reviewable delivery evidence; it is not publication or adapter-rollout authorization.
