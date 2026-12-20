# Authorization

SecurityGate.allows requires foreground app, unlocked device and resolvable package. Opens require explicit Run. Search actions require a separate confirmation. SecurityGate.scoped compares package, bound window and phase-specific evidence; a second fresh snapshot precedes each node action. The execution callback cannot be reused after the phase changes. Unavailable selectors stop or time out. High-risk operations have no action type and are unsupported, even with approval.
