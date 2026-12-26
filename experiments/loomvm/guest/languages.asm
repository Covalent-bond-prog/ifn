js:
    LBU r6, r0, 394
    ADDI r7, r0, ' '
    BNE r6, r7, unknown
    ADDI r5, r0, 5
    ADDI r3, r0, 395
    JAL r0, launch_at
sfm:
    ADDI r6, r0, 'm '
    BNE r7, r6, unknown
    ADDI r5, r0, 6
    JAL r0, launch_path
stock_or_step:
    ADDI r6, r0, 'ep'
    BEQ r7, r6, step_tasks
    ADDI r6, r0, 'oc'
    BNE r7, r6, unknown
    LHU r6, r0, 396
    ADDI r7, r0, 'k'
    BNE r6, r7, unknown
    ADDI r1, r0, 4
    ADDI r2, r0, 1
    ADDI r3, r0, 0
    ADDI r4, r0, 0
    ADDI r10, r0, -1
    JAL r14, transact
    ADDI r4, r2, 0
    JAL r0, print
step_tasks:
    ADDI r6, r0, 4
    BNE r2, r6, unknown
    JAL r0, burst

check_source:
    ADDI r6, r0, 'ec'
    BNE r7, r6, unknown
    LHU r6, r0, 396
    ADDI r7, r0, 'k '
    BNE r6, r7, unknown
    ADDI r3, r0, 398
    ADDI r8, r2, 392
    BEQ r3, r8, bad_fields
    ADDI r5, r0, 9
    JAL r0, edit_file

save_source:
    ADDI r6, r0, 'it'
    BNE r7, r6, unknown
    LHU r6, r0, 396
    ADDI r7, r0, 'e '
    BNE r6, r7, unknown
    ADDI r3, r0, 398
    ADDI r5, r0, 7
    JAL r0, split_fields
append_source:
    ADDI r6, r0, 'pe'
    BNE r7, r6, unknown
    LHU r6, r0, 396
    ADDI r7, r0, 'nd'
    BNE r6, r7, unknown
    LBU r6, r0, 398
    ADDI r7, r0, ' '
    BNE r6, r7, unknown
    ADDI r3, r0, 399
    ADDI r5, r0, 8
    JAL r0, split_fields
compile_source:
    ADDI r3, r0, 396
    ADDI r5, r0, 4
split_fields:
    ADDI r8, r2, 392
    ADDI r6, r3, 0
    ADDI r7, r0, ' '
find_separator:
    BEQ r6, r8, bad_fields
    LBU r1, r6, 0
    BEQ r1, r7, separator
    ADDI r6, r6, 1
    JAL r0, find_separator
separator:
    BEQ r6, r3, bad_fields
    SB r0, r6, 0
    ADDI r1, r0, 4
    BNE r5, r1, edit_file
    ADDI r1, r6, 4
    SLTU r2, r1, r8
    BEQ r2, r0, bad_fields
    LBU r2, r6, 3
    BNE r2, r7, bad_fields
    LBU r2, r6, 1
    ADDI r7, r0, '-'
    BNE r2, r7, bad_fields
    LBU r2, r6, 2
    ADDI r7, r0, 'o'
    BNE r2, r7, bad_fields
move_target:
    LBU r2, r1, 0
    SB r2, r1, -3
    ADDI r1, r1, 1
    BNE r1, r8, move_target
    ADDI r8, r8, -3
edit_file:
    SUB r4, r8, r3
    ADDI r1, r0, 3
    ADDI r2, r5, 0
    ADDI r10, r0, -1
    JAL r14, transact
    LBU r6, r0, 512
    BNE r6, r0, launch_error
    TEXT 512, "OK"
    JAL r0, print
bad_fields:
    TEXT 512, "E_ARGUMENTS"
    JAL r0, print
