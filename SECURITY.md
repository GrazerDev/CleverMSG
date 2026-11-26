# Security Policy

## Reporting a vulnerability

If you discover a way for player-controlled input to produce a clickable, hoverable, or otherwise interactive component (or any other exploit) through CleverMSG, please report it privately:

- Open a **private security advisory** on this repository, or
- Contact the maintainer (Master_Grazer) via the repository profile.

Please do **not** open a public issue with a working exploit. We aim to acknowledge reports within 72 hours.

## Scope

- The `<message>` / `<sender>` / `<target>` placeholders must always render as literal text.
- MiniMessage does not resolve placeholders inside tag attribute values (e.g. `<click:suggest_command:'/msg <sender> '>` stays literal). Any config that "works" by relying on attribute-side substitution is out of scope.
- Player-typed tags must stay inert anywhere they can land — including hover/click attribute values on admin-defined formats.
- Rate limiting (`settings.rate-limit-*`) is anti-spam, not an access control.
- `/msgignore` lists are personal and have no bypass; `clevermsg.bypass-toggle` only affects `/msgtoggle`.
- Config-file (`config.yml`) markup is admin-controlled and out of scope, except where it enables input injection.
- LuckPerms prefix rendering is admin-controlled data and out of scope, except where it enables input injection.
- Platform boundaries: issues reproducible on both Velocity and Paper/Purpur are in scope; platform-specific ones are triaged per platform.
