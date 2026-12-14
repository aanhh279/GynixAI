# Code AI workspace — implementation plan

## Current increment
- Adds a separate Android Code AI route and a compact mobile workspace shell.
- Adds navigation from the chat sidebar.
- Does not pretend that GitHub is connected or that a remote shell is running.
- Does not store GitHub credentials in the Android app.

## Required server-side GitHub integration
A production connection requires a GitHub App registered for GynixAI:
1. Configure the GitHub App ID, client ID, client secret, private key, webhook secret, and HTTPS callback on the server only.
2. Use the GitHub App installation flow so each user chooses the account/organization and repositories.
3. Bind the resulting installation to the authenticated GynixAI user in the server database.
4. Mint short-lived installation access tokens on the server. Never return the App private key or long-lived client secret to Android/iOS.
5. Expose authenticated endpoints for listing installations/repositories, reading repository trees/files, creating an isolated branch, committing reviewed changes, dispatching workflows, and polling workflow runs/artifacts.
6. Verify webhook signatures before accepting workflow status updates.

## Suggested GitHub App permissions
- Metadata: read-only (required).
- Contents: read initially; request write only for AI-generated branches/commits.
- Actions: read initially; request write only to dispatch approved workflows.
- Pull requests: read/write only if the PR workflow is enabled.
- Workflows: do not request by default; only if the product explicitly edits workflow files.

## Remote execution model
- GitHub Actions is the default ephemeral build/test runner. Dispatch a repository workflow only after user approval, then poll the run and surface logs/artifacts.
- Actions runners are not persistent interactive terminals. A persistent shell/workspace is a separate Codespaces integration and has separate billing/quota.
- Use isolated branches and never push AI changes directly to the default branch by default.

## Safety and approval boundaries
- Read-only repository inspection can be enabled after repository selection.
- Show a diff and require explicit approval before writing commits.
- Require a separate confirmation before running workflows that execute repository code.
- Never expose secrets in logs or model context.
- Show the repository, branch, workflow, and requested permissions before execution.

## Not implemented in this increment
- GitHub App registration, OAuth callback, backend token broker, database schema, webhook receiver.
- Actual repository browsing, code editing, Actions dispatch, artifact download, Codespaces.
- iOS Code AI workspace.
- Full Android/iOS localization.
