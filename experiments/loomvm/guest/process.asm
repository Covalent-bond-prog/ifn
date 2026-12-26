launch:
    ADDI r6, r0, 'n '
    BNE r7, r6, unknown
    ADDI r5, r0, 3
launch_path:
    ADDI r3, r0, 396
launch_at:
    ADDI r4, r2, 392
    SUB r4, r4, r3
    BEQ r4, r0, unknown
    ADDI r1, r0, 3
    ADDI r2, r5, 0
    ADDI r10, r0, -1
    JAL r14, transact
    LBU r6, r0, 512
    ADDI r7, r0, 3
    BEQ r6, r7, mpm_result
    BNE r6, r0, launch_error
    JAL r14, begin_line
    LD r1, r0, 520
    JAL r14, number
    PREPEND "PID "
    JAL r14, write_line
burst:
    ADDI r12, r0, -9
    JAL r0, schedule
mpm_result:
    ADDI r5, r0, 10
    ADDI r7, r0, 392
    ADDI r8, r0, 2
    JAL r0, first_page
launch_error:
    ADDI r4, r2, -1
    ADDI r3, r0, 513
    JAL r14, write
    JAL r0, newline

kill:
    ADDI r6, r0, 'll'
    BNE r7, r6, unknown
    ADDI r5, r0, 0
    JAL r0, parse_pid
send:
    ADDI r6, r0, 'nd'
    BNE r7, r6, unknown
    ADDI r5, r0, 1
parse_pid:
    LBU r6, r0, 396
    ADDI r7, r0, ' '
    BNE r6, r7, unknown
    ADDI r3, r0, 397
    ADDI r4, r2, 392
    ADDI r1, r0, 0
    ADDI r2, r0, 10
    ADDI r8, r0, -1
    ADDI r6, r0, 1
    SHR r8, r8, r6
    DIV r8, r8, r2
pid_digit:
    BEQ r3, r4, pid_end
    LBU r6, r3, 0
    ADDI r7, r0, ' '
    BEQ r6, r7, pid_end
    ADDI r6, r6, -48
    SLTU r7, r6, r2
    BEQ r7, r0, bad_pid
    SLTU r7, r8, r1
    BNE r7, r0, bad_pid
    MUL r1, r1, r2
    ADD r1, r1, r6
    SLT r7, r1, r0
    BNE r7, r0, bad_pid
    ADDI r3, r3, 1
    JAL r0, pid_digit
pid_end:
    BEQ r1, r0, bad_pid
    BNE r5, r0, send_line
    BNE r3, r4, bad_pid
    HOST 4
    BNE r1, r0, stale_pid
    TEXT 512, "killed"
    JAL r0, print
send_line:
    BEQ r3, r4, empty_line
    ADDI r2, r3, 1
    SUB r3, r4, r2
    BNE r3, r0, deliver
empty_line:
    ADDI r2, r0, 0
    ADDI r3, r0, 0
deliver:
    HOST 10
    BEQ r1, r0, burst
    ADDI r6, r0, 5
    BEQ r1, r6, too_long
    TEXT 512, "E_NO_READER"
    JAL r0, print
too_long:
    TEXT 512, "E_TOO_LONG"
    JAL r0, print
bad_pid:
    TEXT 512, "E_PID"
    JAL r0, print
stale_pid:
    TEXT 512, "E_STALE"
    JAL r0, print

ps:
    ADDI r6, r0, 2
    BNE r2, r6, unknown
    TEXT 512, "PID STATE RAM(B)"
    ADDI r6, r0, 10
    SB r6, r4, 512
    ADDI r4, r4, 1
    JAL r14, text_out
    SD r0, r0, 224
ps_next:
    LD r1, r0, 224
    ADDI r2, r0, 0
    HOST 8
    BEQ r2, r0, prompt
    SD r2, r0, 224
    JAL r14, begin_line
    ADDI r1, r5, 0
    JAL r14, number
    ADDI r6, r0, 4
    BEQ r4, r6, ps_input
    ADDI r6, r0, 2
    BEQ r4, r6, ps_svc
    ADDI r6, r0, 3
    BEQ r4, r6, ps_fault
    ADDI r6, r0, 5
    BEQ r4, r6, ps_timer
    PREPEND " READY "
    JAL r0, ps_id
ps_timer:
    PREPEND " TIMER "
    JAL r0, ps_id
ps_input:
    PREPEND " STDIN "
    JAL r0, ps_id
ps_svc:
    PREPEND " SVC "
    JAL r0, ps_id
ps_fault:
    PREPEND " FAULT "
ps_id:
    LD r1, r0, 224
    JAL r14, number
    JAL r14, write_line
    JAL r0, ps_next

meminfo:
    ADDI r6, r0, 'mi'
    BNE r7, r6, unknown
    ADDI r5, r0, 0
    JAL r0, info_suffix
cpuinfo:
    ADDI r6, r0, 'ui'
    BNE r7, r6, unknown
    ADDI r5, r0, 1
info_suffix:
    ADDI r6, r0, 7
    BNE r2, r6, unknown
    LHU r6, r0, 396
    ADDI r7, r0, 'nf'
    BNE r6, r7, unknown
    LBU r6, r0, 398
    ADDI r7, r0, 'o'
    BNE r6, r7, unknown
    BNE r5, r0, cpu_report
    ADDI r1, r0, 0
    ADDI r2, r0, 0
    HOST 8
    SD r6, r0, 224
    JAL r14, begin_line
    PREPEND " B"
    ADDI r1, r7, 0
    JAL r14, number
    PREPEND " B | terminal "
    LD r1, r0, 224
    JAL r14, number
    PREPEND " B | free "
    ADDI r1, r8, 0
    JAL r14, number
    PREPEND "RAM "
    JAL r14, write_line
    JAL r0, prompt
cpu_report:
    ADDI r1, r0, 2
    ADDI r2, r0, 1
    ADDI r3, r0, 0
    ADDI r4, r0, 0
    ADDI r10, r0, 16
    JAL r14, transact
    LD r6, r0, 520
    SD r6, r0, 136
    JAL r14, begin_line
    PREPEND " CU/t"
    LWU r1, r0, 140
    JAL r14, number
    PREPEND " CU/t | external "
    LWU r1, r0, 136
    JAL r14, number
    PREPEND "L100 | onboard "
    JAL r14, write_line
    JAL r0, prompt

syscall:
    SLT r6, r13, r0
    BEQ r6, r0, file_svc
    ADDI r6, r0, 1
    BEQ r2, r6, stdout
    ADDI r6, r0, 2
    BNE r2, r6, file_svc
    ADDI r1, r3, 0
    HOST 9
    BNE r1, r0, schedule
    JAL r14, finish_output
    JAL r14, begin_line
    ADDI r1, r11, 0
    JAL r14, number
    PREPEND "stdin "
    JAL r0, report_end
stdout:
    ADDI r1, r3, 0
    HOST 9
    BNE r1, r0, schedule
    LBU r6, r2, 511
    ADDI r6, r6, -10
    SD r6, r0, 248
    ADDI r4, r2, 0
    JAL r14, text_out
    JAL r0, schedule

file_svc:
    ADDI r6, r2, -3
    ADDI r7, r0, 5
    SLTU r6, r6, r7
    BEQ r6, r0, schedule
    ADDI r1, r3, 0
    HOST 12
    BNE r1, r0, schedule
    SLT r6, r13, r0
    BNE r6, r0, file_ticket
    ADDI r13, r0, 2
file_ticket:
    ADDI r9, r2, 0
    ADDI r10, r0, 0
    JAL r14, receipt
    JAL r0, schedule
finish_output:
    LD r6, r0, 248
    BEQ r6, r0, output_done
    SD r0, r0, 248
    JAL r0, linefeed
output_done:
    JALR r0, r14, 0
report_exit:
    JAL r14, finish_output
    JAL r14, begin_line
    LD r1, r0, 160
    JAL r14, number
    PREPEND " = "
    LD r1, r0, 168
    JAL r14, number
    PREPEND "exit "
    JAL r0, report_end
report_fault:
    JAL r14, finish_output
    JAL r14, begin_line
    LD r1, r0, 184
    JAL r14, number
    PREPEND " PC "
    LD r1, r0, 176
    JAL r14, number
    PREPEND " code "
    LD r1, r0, 192
    JAL r14, number
    PREPEND "fault "
report_end:
    JAL r14, write_line
    JAL r0, schedule

begin_line:
    ADDI r3, r0, 639
    ADDI r6, r0, 10
    SB r6, r3, 0
    JALR r0, r14, 0
number:
    ADDI r2, r0, 10
    SLT r5, r1, r0
    BNE r5, r0, digit
    SUB r1, r0, r1
digit:
    REM r6, r1, r2
    SUB r6, r0, r6
    ADDI r6, r6, 48
    ADDI r3, r3, -1
    SB r6, r3, 0
    DIV r1, r1, r2
    BNE r1, r0, digit
    BEQ r5, r0, digits_done
    ADDI r6, r0, '-'
    ADDI r3, r3, -1
    SB r6, r3, 0
digits_done:
    JALR r0, r14, 0
write_line:
    ADDI r4, r0, 640
    SUB r4, r4, r3
    JAL r0, write
