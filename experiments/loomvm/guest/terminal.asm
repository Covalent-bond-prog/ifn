terminal:
    ADDI r13, r0, -4
    HOST 7
    BNE r1, r0, schedule
    SD r0, r0, 216
    BEQ r2, r0, prompt
    LHU r6, r0, 392
    LHU r7, r0, 394
    ADDI r8, r0, 'ls'
    BEQ r6, r8, list
    ADDI r8, r0, 'ca'
    BEQ r6, r8, cat
    ADDI r8, r0, 'he'
    BEQ r6, r8, help
    ADDI r8, r0, 'pw'
    BEQ r6, r8, pwd
    ADDI r8, r0, 'ec'
    BEQ r6, r8, echo
    ADDI r8, r0, 'ex'
    BEQ r6, r8, exit
    ADDI r8, r0, 'ru'
    BEQ r6, r8, launch
    ADDI r8, r0, 'ps'
    BEQ r6, r8, ps
    ADDI r8, r0, 'ki'
    BEQ r6, r8, kill
    ADDI r8, r0, 'se'
    BEQ r6, r8, send
    ADDI r8, r0, 'me'
    BEQ r6, r8, meminfo
    ADDI r8, r0, 'cp'
    BEQ r6, r8, cpuinfo
    ADDI r8, r0, 'js'
    BEQ r6, r8, js
    ADDI r8, r0, 'sf'
    BEQ r6, r8, sfm
    ADDI r8, r0, 'wr'
    BEQ r6, r8, save_source
    ADDI r8, r0, 'ap'
    BEQ r6, r8, append_source
    ADDI r8, r0, 'st'
    BEQ r6, r8, stock_or_step
    ADDI r8, r0, 'ch'
    BEQ r6, r8, check_source
    ADDI r8, r0, 'en'
    BEQ r6, r8, environment
unknown:
    SB r0, r2, 392
    ADDI r2, r2, 1
    ADDI r5, r0, 3
    ADDI r3, r0, 392
    JAL r0, launch_at
environment:
    ADDI r6, r0, 'v'
    BNE r7, r6, unknown
    TEXT 512, "PATH=/os/bin:/bin"
    JAL r0, print
exit:
    ADDI r6, r0, 'it'
    BNE r7, r6, unknown
    ADDI r6, r0, 4
    BNE r2, r6, unknown
    ADDI r6, r0, 1
    SD r6, r0, 216
    HOST 11
    JAL r0, schedule
help:
    ADDI r6, r0, 'lp'
    BNE r7, r6, unknown
    ADDI r6, r0, 4
    BNE r2, r6, unknown
    TEXT 512, "help | pwd | ls [/path] | cat /path | echo text | run /path | ps | kill PID | send PID [text] | meminfo | cpuinfo | exit"
    JAL r14, text_out
    JAL r14, linefeed
    TEXT 512, "write /path text | append /path text | lsc /path.ls -o /bin/file.exl | check /path | js /path.js | sfm /path.sfm | stock | step"
    JAL r14, text_out
    JAL r14, linefeed
    TEXT 512, "env | name or run name searches PATH for name.exl | run /path/name[.exl] | .ls 2 CU/instr | .exl 1 CU/instr"
    JAL r14, text_out
    JAL r14, linefeed
    TEXT 512, "mpm index | mpm list | mpm info name | mpm import name | mpm tools | name.tool [args] | env list | env get NAME"
    JAL r0, print
pwd:
    ADDI r6, r0, 'd'
    BNE r7, r6, unknown
    TEXT 512, "/"
    JAL r0, print
echo:
    ADDI r6, r0, 'ho'
    BNE r7, r6, unknown
    ADDI r6, r0, 4
    BEQ r2, r6, newline
    LBU r6, r0, 396
    ADDI r7, r0, ' '
    BNE r6, r7, unknown
    ADDI r4, r2, -5
    BEQ r4, r0, newline
    ADDI r3, r0, 397
    JAL r14, write
    JAL r0, newline

list:
    ADDI r6, r0, 'c '
    BEQ r7, r6, compile_source
    ADDI r5, r0, 1
    ADDI r6, r0, 2
    BNE r2, r6, list_path
    ADDI r6, r0, '/'
    SB r6, r0, 395
    ADDI r2, r0, 4
    JAL r0, list_request
list_path:
    LBU r6, r0, 394
    ADDI r7, r0, ' '
    BNE r6, r7, unknown
    ADDI r6, r0, 3
    BEQ r2, r6, unknown
list_request:
    ADDI r7, r0, 393
    ADDI r8, r2, -1
    JAL r0, first_page
cat:
    ADDI r6, r0, 't '
    BNE r7, r6, unknown
    ADDI r6, r0, 4
    BEQ r2, r6, unknown
    ADDI r5, r0, 2
    ADDI r7, r0, 394
    ADDI r8, r2, -2
first_page:
    ADDI r12, r0, 0
    SB r5, r0, 208
    SH r7, r0, 210
    SB r8, r0, 212
    JAL r0, page
resume_page:
    LBU r5, r0, 208
    LHU r7, r0, 210
    LBU r8, r0, 212
page:
    SB r12, r7, 0
    ADDI r6, r0, 8
    SHR r6, r12, r6
    SB r6, r7, 1
    ADDI r1, r0, 3
    ADDI r2, r5, 0
    ADDI r3, r7, 0
    ADDI r4, r8, 0
    ADDI r10, r0, -1
    JAL r14, transact
    ADDI r4, r2, -1
    BEQ r4, r0, newline
    ADD r12, r12, r4
    ADDI r3, r0, 513
    JAL r14, write
    LBU r6, r0, 512
    ADDI r1, r0, 1
    BEQ r6, r1, next
    JAL r0, newline
print:
    ADDI r3, r0, 512
    JAL r14, write
newline:
    ADDI r12, r0, 0
    JAL r14, linefeed
prompt:
    TEXT 512, "loom:/$ "
    ADDI r3, r0, 512
    JAL r14, write
    HOST 11
    JAL r0, schedule
linefeed:
    ADDI r6, r0, 10
    SB r6, r0, 512
    ADDI r4, r0, 1
text_out:
    ADDI r3, r0, 512
write:
    ADDI r1, r0, 1
    ADDI r2, r0, 1
    ADDI r10, r0, 0
    JAL r0, transact
