# NOT IMPLEMENTED — MCP

No external tools, socket listener or server discovery. Adding any requires identity verification, fixed input schemas, a per-tool user permission, bounded response size, timeout and cancellation. Never map tool output directly to Android actions.

Planning.kt Registry covers built-in actions only, with dispatch and stop owned by Engine and AgentModel. It is not an MCP transport.
