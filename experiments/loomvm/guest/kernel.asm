boot:
    ADDI r13, r0, -1
    ADDI r1, r0, 384
    BNE r15, r1, failed
    ADDI r1, r0, 6
    ADDI r2, r0, 7
    MUL r1, r1, r2
    SD r1, r0, 128
    LD r2, r0, 128
    ADDI r1, r0, 42
    BNE r2, r1, failed

    ADDI r13, r0, -2
    HOST 0
    BNE r1, r0, failed
    ADDI r6, r0, 2048
    SLTU r6, r2, r6
    BNE r6, r0, failed
    BEQ r3, r0, failed
    SW r2, r0, 128
    SW r3, r0, 132
    ADDI r1, r0, 2
    ADDI r2, r0, 1
    ADDI r3, r0, 0
    ADDI r4, r0, 0
    ADDI r10, r0, 16
    JAL r14, transact
    LD r1, r0, 128
    LD r2, r0, 512
    BNE r1, r2, failed
    LWU r1, r0, 520
    ADDI r2, r0, 2
    BNE r1, r2, failed
    LD r1, r0, 520
    SD r1, r0, 136

    ADDI r13, r0, -3
    TEXT 384, "LoomOS L100 OK"
    ADDI r1, r0, 1
    ADDI r2, r0, 1
    ADDI r3, r0, 384
    ADDI r10, r0, 0
    JAL r14, transact
    ADDI r13, r0, 1
    SD r13, r0, 144

schedule:
    HOST 3
    ADDI r6, r0, 20
    AND r6, r2, r6
    BEQ r6, r0, resume
    HOST 0
    SW r2, r0, 128
    SW r3, r0, 132
    ADDI r6, r0, 16
    AND r6, r5, r6
    BNE r12, r0, resume
    BNE r6, r0, terminal
resume:
    BEQ r12, r0, next
    SLT r6, r12, r0
    BEQ r6, r0, resume_page
    ADDI r12, r12, 1
    BNE r12, r0, next
    JAL r14, finish_output
    JAL r0, prompt
next:
    ADDI r1, r11, 0
    SLT r6, r13, r0
    BNE r6, r0, interactive_next
    HOST 1
    ADDI r3, r0, -1
    JAL r0, found
interactive_next:
    ADDI r2, r0, 1
    HOST 8
found:
    BNE r2, r0, dispatch
    BEQ r11, r0, idle
    ADDI r11, r0, 0
    JAL r0, next
idle:
    BEQ r12, r0, sleep
    SLT r6, r12, r0
    BEQ r6, r0, resume_page
    ADDI r12, r0, 0
    JAL r0, prompt
sleep:
    WAIT
    JAL r0, schedule

dispatch:
    ADDI r11, r2, 0
    ADDI r1, r11, 0
    ADDI r2, r0, 32
    RUN
    ADDI r6, r0, 5
    BEQ r1, r6, fault
    ADDI r6, r0, 1
    BNE r1, r6, schedule
    BNE r2, r0, syscall
    SD r5, r0, 160
    SD r3, r0, 168
    LD r6, r0, 152
    ADDI r6, r6, 1
    SD r6, r0, 152
    ADDI r1, r3, 0
    HOST 4
    SLT r6, r13, r0
    BNE r6, r0, report_exit
    JAL r0, schedule
fault:
    SD r2, r0, 176
    SD r4, r0, 184
    SD r3, r0, 192
    LD r6, r0, 200
    ADDI r6, r6, 1
    SD r6, r0, 200
    ADDI r1, r3, 0
    HOST 4
    SLT r6, r13, r0
    BNE r6, r0, report_fault
    JAL r0, schedule

transact:
    HOST 5
    BNE r1, r0, failed
    ADDI r9, r2, 0
receipt:
    HOST 3
    WAIT
    ADDI r1, r9, 0
    ADDI r2, r0, 512
    ADDI r3, r0, 128
    HOST 6
    ADDI r6, r0, 4
    BEQ r1, r6, receipt
    BNE r1, r0, failed
    BNE r3, r0, failed
    BEQ r2, r10, received
    SLT r6, r10, r0
    BEQ r6, r0, failed
received:
    JALR r0, r14, 0

failed:
    SD r13, r0, 144
halt:
    HOST 3
    WAIT
    JAL r0, halt
