# Working rules for Claude

## Model and effort by kind of work

- **Planning** (design, breaking work into steps, deciding approach): use Opus at medium effort.
- **Writing code**: delegate to a subagent running Sonnet at medium effort.
- **Executing tasks** (building, running tests, watching CI or command output, downloads, environment setup): delegate to a subagent running Haiku at medium effort.
