---
navigation:
  title: LoomOS
  icon: ifn:factory_controller_panel
  parent: ifn:index.md
  position: 21
---

# LoomOS

LoomOS runs on the [factory controller](../factory/controller.md). LoomShell is the command interface you see at a local panel or on a connected wireless terminal. Enter commands there to inspect a machine, open a file or check a job. For a repeatable process, save a script with nano or vim and ask the system to run it.

## Start from the panel

Supply FE to the input hatch, insert the boot disk in A and install at least one 1K factory memory card. A data disk in B is optional. Right-click a formed controller panel. On first use the owner runs `passwd` and enters a new password at the separate prompt. Use `help` for commands, Tab to complete names and paths, and Up to recall the last command.

## Run an executable

Type `kernel` to check for `READY`. Try `check /os/lib/hello.ls`, then `lsc /os/lib/hello.ls -o /bin/hello.exl` as root. Check the returned job number with `ps`. When compilation finishes, type `hello` or `run /bin/hello`. The sample prints `12`. Installed commands are looked up in `/os/bin` then `/bin`. Use `/home` for your scripts.

With K0, `run` on LS source costs 2 CU per user instruction. EXL costs 1 CU. Loading, kernel work and device calls have separate costs. Use `legacy` for scripts that depend on dynamic objects or callback RPC. Run `.js` and `.sfm` files with `run` or their `js` and `sfm` commands. Use `pause 3`, `resume 3` and `send 3 hello` to control job 3 and answer a waiting input request.

## Manage services

`service list` shows startup settings and current state. The owner can register a saved script with `service enable line /home/line.sfm` and start it immediately with `service start line`. Use `restart`, `stop`, `disable` or `remove` to restart, stop, turn off automatic startup or unregister it. Automatic startup requires the original factory, boot volume and owner. Services start from the beginning after a cold boot.

`network`, `storage` and `sshd` start by default. Stopping storage takes disk B and file services offline. To share a page, save `/home/index.html`, run `service start httpd`, then `request localhost httpd get /`. Enable `gitd` or `dfsd` only when you intend to share repository history or files. These read-only services use the in-game network. For another factory, grant a specific method with `firewall allow <factory-uuid> httpd 1 get`. Revoke it with `firewall deny` and the same arguments.

## Boot checks and minimal maintenance mode

Both panels share one Loom L100. It supplies **2 CU/t** exclusively to this factory's scripts, ME orders and interactive calls. The selected external source adds capacity. Local computation continues if the pool drops out. Network operations still require a connection. Use `cpuinfo` for totals and `compute` for sources and usage.

A powered factory that cannot boot shows **Maintenance** and a `[ROM]` prompt. Type `help` for available commands. Use `meminfo`, `devices`, `ping` and read-only `power`. Existing permissions still apply to `ls`, `tree`, `df` and `cat` on mounted volumes. Use `more` to continue reading. Editing, starting jobs and publishing patterns are disabled. Boot retries automatically after repairs. Use `reboot` to repeat the checks manually.

| Code | Action |
| --- | --- |
| IFN-1001 | Halted. Check idle demand with `power` and supply FE to the input hatch. |
| IFN-1101 | Add a card to the onboard 1 KiB to reach the 2 KiB minimum. |
| IFN-1201 | Insert a factory disk into the first drive slot, A. |
| IFN-1202 to 1204 | Check the volume, kernel or duplicate IDs. Back up before restoring. |
| IFN-1303 | Onboard only. Check pool admission, channels and priority. |

Type `err IFN-1101` or `err 1101` for a remedy, or `err` for all codes. Removing RAM keeps older jobs that still fit. A halt or maintenance stop ends standalone jobs. Restart them manually. Accepted ME orders retain buffered items and resume with the original disks and network, sufficient memory and power.

## Read the prompt

The prompt shows the player, login location and working directory. In `Alex(root)@local:/data $`, Alex is the factory owner working locally in `/data`. Other local users see their own names. A disconnected wireless terminal shows `Alex@wireless $`. SSH replaces the location with the router's IP. Each echoed command keeps the prompt it was submitted under. Password entry is hidden.

Press **Enter** to run a command. Command names ignore case, so `LS` and `ls` both list files. Filenames, LoomScript identifiers and passwords are case-sensitive.

Use `cd /data`, `pwd` and `ls` to enter the data volume, display your location and list the directory. Here `nano card.loom` edits `/data/card.loom`. Use `cd ..` for the parent or `cd /` for root. Each player has a working directory. Reopening the wireless terminal during an SSH login restores it.

| Path | Contents and checks |
| --- | --- |
| `/os/kernel`, `/os/rc.loom` | Kernel notes and startup source on the boot disk. Run `cat /os/kernel` to check disk A. |
| `/os/etc` | `compute.json` stores compute preferences alongside DHCP and routing configuration files. Run `ls /os/etc` to list them. |
| `/os/lib`, `/os/help` | System examples and help. Read a complete sequence with `cat /os/lib/sequence.loom`. |
| `/data` | Root of disk B for your own files. If the volume is missing, check the second drive slot. |
| `/tmp`, `/jobs` | System directories. Use `orders` for live orders. |

## Files and directories

Start with `tree -L 2 /` to see two levels of the directory tree. Run these commands one at a time as root to set up a production line. The last step requires a disk in slot B and the `storage` service.

~~~text
mkdir -p /home/line/src
cp /os/lib/hello.ls /home/line/src/main.ls
tree -ah /home/line
find /home -name '*.ls' -type f
cp -r /home/line /data/backup
~~~

`ls -lah` shows hidden entries, sizes and modification times. `ls -R` lists paths recursively. Use `tree -d` for directories only and `-f` for full paths. In `find -name` patterns, `*` matches any number of characters and `?` matches one. Use `-type d` to find directories. Type `more` for the next page. A different command ends paging. Use `clear` to clear the screen.

`file` identifies types by extension. `stat` adds the byte count and UTC modification time. Older files and built-in resources without a timestamp show `-`. `df -h` reports actual disk usage, reserved space and free space. `du -h /home` adds up UTF-8 file sizes under this directory. `du /` counts built-in files and skips disk B.

Changes require root. Quote paths containing spaces. `touch` creates an empty file or updates its timestamp. `mv` moves or renames a file or directory. Both `cp` and `mv` place the source inside an existing directory and stop on a name conflict. A move between disks writes the destination first. An interruption can leave two copies. Use `rmdir` for empty directories and `rm` for files. **`rm -r` immediately deletes a directory and all of its contents.**

**Back up the world before upgrading.** Browsing keeps older disks intact. The first successful write upgrades each disk to LFS2, which stores empty directories and modification times. Older versions that only support LFS1 cannot read the upgraded disk.

## Text encoding and line endings

File contents and text pipes use UTF-8. Writes add no BOM. Convert GBK or UTF-16 files to UTF-8 before importing them. The parsers for `.ls`, `.js`, `.sfm` and `.sh` accept LF, CRLF and CR and ignore one leading UTF-8 byte order mark (BOM). Parsing leaves the source file intact. The loader also accepts one leading BOM and one final line break in a user EXL file. Keep the Base64 body on one line.

`cat.exl`, `std/fs.read` and `std/process.write` preserve a BOM, blank lines, line endings and the presence or absence of a final newline in ordinary text. The `>>` operator appends directly to the existing text without inserting a separator. Try `echo -n "done" >> log` to append without a trailing newline. Invalid UTF-8 or an incomplete Unicode character raises `E_ENCODING`. Check the input or restore a backup. A rejected write leaves the original file intact.

Nano and Vim display line endings uniformly. Saving an unchanged file preserves its original contents. After edits, the editors use CRLF if present in the original, then CR if present, otherwise LF. The editor limit is 12,000 UTF-16 code units and the disk limit is 16 KiB per file. If restoring the line endings exceeds the limit, shorten the draft and save again.

## Filter and save shell output

Use `which tree` to identify a built-in or `which hello` to locate an installed `hello.exl`. These commands create a log, record two warnings and count occurrences of each warning.

~~~text
mkdir -p /home/line
echo "WARN input empty" > /home/line/shift.log
echo "WARN input empty" >> /home/line/shift.log
grep WARN /home/line/shift.log | sort | uniq -c
find /home -type f -name '*.ls' | wc -l
devices | head -n 5
~~~

`>` creates a file and returns `E_EXIST` if it already exists. `>>` appends or creates a missing file. Both require root and protect `/os`, `.exl` and `.lvm`. `echo` adds a newline by default. Use `-n` to omit it. Quote spaces, `|` and `>` in text or paths.

`grep` matches literal text. Use `-i` to ignore case, `-n` for line numbers, `-v` to invert the match and `-c` to count matching lines. `head` and `tail` show the first or last ten lines by default. `wc -l` counts newlines, `-w` counts words, `-m` counts characters and `-c` counts UTF-8 bytes. `sort -r` reverses the order, `sort -u` sorts and removes duplicates, and `uniq` groups adjacent duplicates.

Use up to seven of these filters after file queries, `cat`, `echo`, `which`, `pwd`, `ps`, `devices`, `orders`, `dmesg` or `kernel`. Piped `ls` sends one entry per line. If text between built-ins exceeds 65,536 UTF-16 code units, narrow the query to avoid `E_OUTPUT_LIMIT`. Files are limited to 16 KiB. Maintenance mode disables pipes and redirection.

## Customize the LoomScript utilities

LoomUtils includes eight LS programs. In the interactive shell, `cat`, `grep`, `sort`, `uniq`, `head`, `tail`, `wc` and `tree` remain built-in shortcuts. Use `head.exl`, `run head` or `run /os/bin/head.exl` to start a K0 program. The `run head` form checks the working directory first. The commands below use the installed tools.

~~~text
ls /os/src/loomutils
which head.exl
cat /os/help/start.txt | head.exl -n 5 | wc.exl -l
tree.exl -L 1 /os/src/loomutils
~~~

The third command returns `5`. **One job ID controls the whole pipeline.** Use `ps 3` to see its output or `kill 3` to stop it, replacing `3` with the ID you received. A local job keeps running after the terminal closes. The default for `head.exl` and `tail.exl` is ten lines. Use `-n` to change it. `wc.exl` accepts `-lwcm`. All three read a file when given a path and read pipe input otherwise. `tree.exl` starts in the current directory and accepts `-a`, `-d`, `-f` and `-L 0` through `-L 16`. The default depth is 16.

Try `cat.exl /os/lib/hello.ls | grep.exl -F vm | sort.exl | uniq.exl -c` to count occurrences of each line containing `vm`. All four tools read from a pipe when you omit the file or use `-` for it.

- `cat.exl [-n] [file…]` joins files in order. Use `-n` for continuous line numbers.
- `grep.exl [-invcF] text [file]` matches literal text. The `-i` option ignores case for ASCII letters only. Use `-n` for line numbers, `-v` to invert the match and `-c` for a count. Use `grep.exl -F -- "-n" file` to search for text starting with a dash. A match returns 0, no match returns 1 and invalid arguments return 2.
- `sort.exl [-ru] [file]` sorts lines. Use `-r` for reverse order and `-u` for unique lines. `uniq.exl [-c] [file]` groups adjacent duplicates and `-c` prefixes each group with its count. Sort first to count duplicates anywhere in the file.
- `grep.exl`, `sort.exl` and `uniq.exl` recognize LF, CRLF and CR and end each output line with LF. Use plain `cat.exl` to preserve the original text.

The bundled sources and executables are read-only. As root, copy the source, change `let count = 10;` to `let count = 3;`, save your copy and exit the editor before compiling.

~~~text
cp /os/src/loomutils/head.ls /home/myhead.ls
vim /home/myhead.ls
lsc /home/myhead.ls -o /bin/myhead.exl
~~~

Wait for the compiler job to show `DONE K0`. Run `cat /os/help/start.txt | myhead` and check the new job. You should see three lines with `help`, `cpuinfo` and `meminfo`. To start your own filter, try this program that preserves blank lines and trailing newlines.

~~~ls
import "std/process" as proc;
proc.write(proc.stdin());
return 0;
~~~

Each `stdin()` call returns the entire input for this stage, or empty text without a pipe. `write(text)` preserves the text exactly. `print` adds a newline. `resolve(path)` uses the launch directory to produce an absolute path for `std/fs`. Interactive `readLine()` still takes input from `send`.

Each program runs to completion before passing its output onward. Stage input and output are each limited to 16 KiB and the available job memory. Reduce the input or add RAM if you see `E_NO_MEMORY` or `E_OUTPUT_LIMIT`. Use native K0 programs in pipelines. Legacy fallback is unavailable. The shell commits `>` or `>>` only after every program exits with code 0 and it verifies that the target contents and disk identity are unchanged. Any file or machine operations the programs performed themselves still take effect.

## Run a batch of commands with .sh

LoomShell runs `.sh` files entirely in the game. All paths refer to factory disks. Try the bundled script one command at a time. Use `ps <job>` with each returned ID to see the result.

~~~text
check /os/lib/tools.sh
sh /os/lib/tools.sh
run /os/lib/tools.sh grep
~~~

`check` checks the shell syntax without running commands. The shell looks up commands and files at runtime. The second command counts the utility sources and normally prints `8`. The third passes `grep` as the first argument and prints `grep.ls`. Read the script with `cat /os/lib/tools.sh`.

~~~text
cd /os/src/loomutils || exit 2
if test -z "$1"; then
    ls | wc -l
else
    ls | grep -F -- "$1"
fi
~~~

`cd` changes only the script's working directory. Write one command or pipeline per line. A `#` at the start of a word starts a comment. Use `&&` to continue on success and `||` to continue on failure. Each pipeline stage waits for the previous one to succeed. Inside a script, `cat`, `grep`, `sort`, `uniq`, `head`, `tail`, `wc` and `tree` run the installed EXL programs.

`$0` is the script path. `$1` through `$9` are positional arguments and expand to empty text when missing. `$#` gives the argument count and `$?` gives the last exit code. Double quotes allow arguments and environment variables such as `$PATH` to expand. Single quotes preserve literal text. Use `test -f path` for a file, `-d` for a directory, `-e` for existence, `-z` for empty text and `-n` for nonempty text. Compare strings with `=` or `!=`.

Handle ordinary failures such as a missing match with `if` or `||`. Use `exit 0` for success and `exit 1` through `exit 255` for failure. Omitting the code keeps the previous status. Writes require root. Permission failures, disk changes and kernel faults stop the job. Stopping a job preserves earlier writes.

The script and its commands share one PID. Use `pause`, `resume` and `kill` to control it. The source, arguments and accumulated output share job memory. Output is capped at 16 KiB. Each pipeline supports up to eight stages, and `if` may nest 16 levels deep. Commands and branch jumps together are limited to 256. For `E_SH_SYNTAX line N`, check the syntax near line N. Put pipes and redirection inside the script. Nested `.sh` calls, loops, background commands and `legacy` are unsupported.

## Pass arguments to a program

At the interactive prompt, use `$NAME` as a separate word to expand a variable. `run` and `sh` pass the value as one argument, including spaces, quotes, `|` and `>`. Use single quotes to pass a literal `$NAME`. Scripts also expand variables inside double quotes.

Save the following script as `/home/line.ls` and run `run /home/line.ls "Line A"`. Check its output with `ps`. You can also compile it with `lsc /home/line.ls -o /bin/line.exl` and then run `line "Line A"`.

~~~ls
import "std/process" as proc;
print proc.cwd();
if (proc.argc() > 1) { print proc.argv(1); }
~~~

`argc()` includes the program. `argv(0)` is its absolute path. User arguments start at `argv(1)`. An invalid index raises `E_OOB`. `cwd()` keeps the working directory at launch, even if you use `cd` afterwards. `std/fs` still takes absolute paths.

`run file publish` publishes a pattern. Use `run /home/line.ls -- publish` to pass the word `publish` to your program. Quote paths with spaces. `""` passes an empty argument. JS can call `mpm.call("std/process.argv", 1)`.

## Write, save and publish

Run standalone scripts with `run PATH`. Try `run /os/lib/hello.ls`, then `ps` for the job list and `ps 1` for job 1's output. `top` refreshes every second. Exit with `q` or Ctrl+C. Use `kill 1` to stop job 1 and `deps PATH` to list dependencies. Jobs continue after closing the terminal and stop when the factory unloads or the server restarts.

As root, use `nano <path>` to open or create a file. Press **Ctrl+S** to save and use `cat <path>` to check it after leaving the editor. `run <path>` starts a standalone job. Use the job number it prints with `ps <job>` to read its output. For a file declaring an ME pattern, use `run <path> publish`. This registers an orderable target. Processing begins when ME dispatches the order. Publish again after editing. See [factory patterns](card.md) for a complete file and how to withdraw it.

## Edit with Vim keys

As root, enter `vim /home/demo.ls` and press **i** to start typing. Insert mode shares nano's highlighting, device previews and **Tab** completion. Press **Esc** to return to normal mode, type `:wq` and press **Enter** to save and quit. If the write fails, the editor shows the error and keeps your draft open.

- `:w` saves and `:q` quits. A `[+]` beside the filename marks unsaved changes. Use `:q!` to discard them.
- Use `h j k l` for left, down, up and right, `w b` to move by word and `gg G` for the first or last line. Type `:12` and press **Enter** to jump to line 12.
- Use `o` to open a line below, `x` to delete a character, `dd` to cut a line, `yy` to copy a line and `p` to paste. Try `3dd` to cut three lines. Undo with `u` and redo with **Ctrl+R**.
- Press `v` to select characters or `V` to select lines. Move the cursor to extend the selection, then use `y` to copy, `d` to cut or `c` to change the selection.
- Type `/print` and press **Enter** for a literal search. Repeat with `n` or reverse the direction with `N`.

## Operation, diagnostics and recovery

- `compute` lists sources. Default priority is main-network pool, Neo ECO computing subsystem, Quantum Computer, then AE2 Crafting CPU. Edit `priority` in `/os/etc/compute.json` using `pool`, `neoeco`, `quantum` and `ae2`. Setting `fallback` to false tries only the first entry.
- `resources quartz` searches main-network inventory. `devices` lists local machines and `inspect IP east` checks the east face. Use `dmesg` for recent session messages and `cancel` to cancel interactive waiting or planning.
- `orders` shows order UUIDs and factory buffers. For a missing product, check the machine output first. After a successful callback, hold a matching product and run `deliver UUID` to supply it. `recover UUID` ends this factory's order and retrieves the remaining buffered items. Check the machine for ingredients it already received.
- See [Wireless Terminal](../factory/wireless.md) for remote access and [Energy Hatches](../factory/power.md) for power commands.

## Network and extension commands

`resolve <name>` queries an A record. `ping <address-or-name>` checks reachability. Use `route list` for next hops, `firewall list` for methods this factory allows and `tunnel list` for saved remote services. See [cross-factory communication](network.md) for arguments and permissions at each end.

`mpm index` lists packages discovered in this session, `mpm tools` lists executables and `env` shows environment variables. Available machine commands depend on the modpack. Use `mpm info <package-or-index>` to inspect the local registration. See [MPM package management](mpm.md).

## Keyboard controls

With an empty command line, the right panel shows shortcuts. Type `c` to see matches such as `cancel`, `cat`, `cd` and `compute` with descriptions. Click a suggestion or press **Alt+its number** to insert it. Press **Enter** to execute. **Tab** accepts the current suggestion. **Ctrl+Space** opens completion, Up/Down selects, and **Enter** accepts. This works in narrow windows too. In nano, suggestions include identifiers, declarations and imported libraries.

**Ctrl+F** searches output or the document. **Enter / Shift+Enter** moves to the next or previous match, wrapping at the end. **Ctrl+H** replaces text in the current command or document. **Tab** switches to replacement text. **Enter** replaces one match at a time. Leave the replacement blank to delete matches. **Esc** closes the bar.

Both editors support **Ctrl+A** to select all, **Ctrl+C** to copy a selection and **Ctrl+V** to paste. In nano, **Ctrl+X** cuts selected text or exits with no selection. **Ctrl+S** saves. On an empty selection in the command line, **Ctrl+C** cancels the current request.

## Resume a session

Reopening the same factory's local LoomShell restores your directory, output, last command, unfinished input and scroll position. Both nano and vim restore the draft and cursor. Vim resumes in normal mode. The world saves the session across game restarts. Press **Ctrl+S** or use `:w` in vim to write a draft to disk. Saving checks the original file in case a disk was swapped or another terminal edited it.

SSH pages last for the current login. Reopening the wireless terminal resumes the session. Type `exit` or leave the game to end it. Closing a password prompt cancels password entry.

## Restore factory settings

At the factory's local terminal, the owner can run `factory-reset` to review the scope and then `factory-reset --confirm` to proceed. This erases custom files and settings on A and restores the ROM system files. Save production scripts you want to keep to `/data` on B first. The data disk, inventories and stored energy are preserved.

Resetting stops this factory's scripts and SSH sessions, clears local terminal drafts, published patterns, software routes, firewall rules and tunnels, and restores the default power policy. Use `orders` to check outstanding ME orders and deliver or recover their materials before retrying. After reset, run `passwd` locally to set a new root password.
