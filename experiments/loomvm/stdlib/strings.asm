str_concat:
    BEQ r2,r0,str_ok
    BNE r1,r0,str_join
    ADDI r1,r2,0
    JAL r0,str_ok
str_join:
    ADDI r7,r2,0
    ADDI r2,r1,0
    LWU r4,r2,-8
    LWU r5,r2,-4
    ADD r3,r2,r4
    LWU r8,r7,-8
    LWU r9,r7,-4
    ADD r4,r4,r8
    ADD r5,r5,r9
    JAL r13,str_alloc
    ADDI r6,r1,0
    JAL r13,str_copy
    ADDI r2,r7,0
    ADD r3,r7,r8
    JAL r13,str_copy
    JAL r0,str_ok

str_alloc:
    ADDI r11,r4,16
    ADD r11,r12,r11
    ADDI r1,r0,-8
    AND r11,r11,r1
    SLTU r1,r15,r11
    BNE r1,r0,str_no_memory
    SW r4,r12,0
    SW r5,r12,4
    ADDI r1,r12,8
    ADDI r12,r11,0
    SD r0,r12,-8
    JALR r0,r13,0
str_materialize:
    BEQ r4,r0,str_zero
    ADD r3,r2,r4
    JAL r13,str_alloc
    ADDI r6,r1,0
    JAL r13,str_copy
    JAL r0,str_ok
str_copy:
    LBU r11,r2,0
    SB r11,r6,0
    ADDI r2,r2,1
    ADDI r6,r6,1
    BNE r2,r3,str_copy
    JALR r0,r13,0

str_compare:
    BEQ r1,r2,str_zero
    BEQ r1,r0,str_less
    BEQ r2,r0,str_greater
    LWU r3,r1,-8
    LWU r4,r2,-8
str_compare_loop:
    BEQ r3,r0,str_left_end
    BEQ r4,r0,str_greater
    LBU r5,r1,0
    LBU r6,r2,0
    BNE r5,r6,str_difference
    ADDI r1,r1,1
    ADDI r2,r2,1
    ADDI r3,r3,-1
    ADDI r4,r4,-1
    JAL r0,str_compare_loop
str_difference:
    ADDI r7,r0,2
    ADDI r8,r0,8
    ADDI r3,r5,-238
    ADDI r4,r6,-238
    SLTU r3,r3,r7
    SLTU r4,r4,r7
    MUL r3,r3,r8
    MUL r4,r4,r8
    ADD r5,r5,r3
    ADD r6,r6,r4
    SLTU r7,r5,r6
    BNE r7,r0,str_less
str_greater:
    ADDI r1,r0,1
    JAL r0,str_ok
str_left_end:
    BEQ r4,r0,str_zero
str_less:
    ADDI r1,r0,-1
    JAL r0,str_ok

str_next:
    LBU r7,r1,0
    ADDI r1,r1,1
    ADDI r8,r0,128
    SLTU r9,r7,r8
    BNE r9,r0,str_next_done
    ADDI r6,r0,128
    ADDI r9,r0,1
    ADDI r8,r7,-192
    ADDI r11,r0,32
    SLTU r11,r8,r11
    BNE r11,r0,str_more
    ADDI r6,r0,2048
    ADDI r9,r0,2
    ADDI r8,r7,-224
    ADDI r11,r0,16
    SLTU r11,r8,r11
    BNE r11,r0,str_more
    ADDI r11,r0,5
    SHL r6,r6,r11
    ADDI r9,r0,3
    ADDI r8,r7,-240
    SLTU r11,r8,r11
    BEQ r11,r0,str_range
str_more:
    ADDI r7,r8,0
str_tail:
    BEQ r1,r2,str_range
    LBU r8,r1,0
    ADDI r1,r1,1
    ADDI r8,r8,-128
    ADDI r11,r0,64
    SLTU r11,r8,r11
    BEQ r11,r0,str_range
    ADDI r11,r0,6
    SHL r7,r7,r11
    OR r7,r7,r8
    ADDI r9,r9,-1
    BNE r9,r0,str_tail
    SLTU r8,r7,r6
    BNE r8,r0,str_range
    ADDI r8,r0,11
    SHR r8,r7,r8
    ADDI r11,r0,27
    BEQ r8,r11,str_range
    ADDI r11,r0,544
    SLTU r11,r8,r11
    BEQ r11,r0,str_range
    ADDI r11,r0,32
    SLTU r9,r8,r11
    ADDI r11,r0,2
    SUB r9,r11,r9
str_next_done:
    JALR r0,r13,0

str_decode:
    BEQ r2,r0,str_zero
    SLT r3,r2,r0
    BNE r3,r0,str_range
    ADDI r3,r1,0
    ADDI r4,r2,0
    ADD r2,r1,r2
    ADDI r5,r0,0
str_decode_loop:
    JAL r13,str_next
    ADD r5,r5,r9
    BNE r1,r2,str_decode_loop
    ADDI r2,r3,0
    JAL r0,str_materialize

str_slice:
    BEQ r1,r0,str_zero
    LWU r4,r1,-4
    SLT r5,r2,r0
    BEQ r5,r0,str_start_ready
    ADD r2,r2,r4
    SLT r5,r2,r0
    BEQ r5,r0,str_start_ready
    ADDI r2,r0,0
str_start_ready:
    SLT r5,r3,r0
    BEQ r5,r0,str_end_positive
    ADD r3,r3,r4
str_end_positive:
    SLT r5,r4,r3
    BEQ r5,r0,str_end_ready
    ADDI r3,r4,0
str_end_ready:
    SLT r5,r2,r3
    BEQ r5,r0,str_zero
    BNE r2,r0,str_partial
    BEQ r3,r4,str_ok
str_partial:
    SUB r3,r3,r2
    ADDI r4,r2,0
    LWU r2,r1,-8
    ADD r2,r2,r1
str_skip:
    SLT r5,r0,r4
    BEQ r5,r0,str_begin
    JAL r13,str_next
    SUB r4,r4,r9
    JAL r0,str_skip
str_begin:
    ADD r3,r3,r4
    BEQ r3,r0,str_zero
    ADDI r4,r1,0
    ADDI r5,r0,0
str_take:
    JAL r13,str_next
    ADD r5,r5,r9
    SUB r3,r3,r9
    SLT r8,r0,r3
    BNE r8,r0,str_take
    BEQ r3,r0,str_taken
    ADDI r1,r1,-4
    ADDI r5,r5,-2
str_taken:
    ADDI r2,r4,0
    SUB r4,r1,r2
    JAL r0,str_materialize

str_char:
    ADDI r3,r0,1
    JAL r0,str_at
str_code:
    ADDI r3,r0,0
str_at:
    BEQ r1,r0,str_outside
    LWU r4,r1,-4
    SLTU r5,r2,r4
    BEQ r5,r0,str_outside
    ADDI r4,r2,0
    LWU r2,r1,-8
    ADD r2,r2,r1
str_at_loop:
    ADDI r5,r1,0
    JAL r13,str_next
    SUB r4,r4,r9
    SLT r8,r4,r0
    BEQ r8,r0,str_at_loop
    BEQ r3,r0,str_unit
    ADD r4,r4,r9
    BNE r4,r0,str_zero
    ADDI r2,r5,0
    SUB r4,r1,r2
    ADDI r5,r9,0
    JAL r0,str_materialize
str_unit:
    ADDI r1,r7,0
    ADDI r8,r0,1
    BEQ r9,r8,str_ok
    ADDI r8,r0,54
    ADDI r9,r0,10
    ADDI r4,r4,2
    BNE r4,r0,str_trailing
    SHR r1,r1,r9
    ADDI r1,r1,-64
    JAL r0,str_surrogate
str_trailing:
    ADDI r8,r8,1
    ADDI r7,r0,1023
    AND r1,r1,r7
str_surrogate:
    SHL r8,r8,r9
    ADD r1,r1,r8
    JAL r0,str_ok
str_outside:
    ADDI r1,r3,-1
    JAL r0,str_ok

str_fromCodePoint:
    ADDI r2,r1,0
    ADDI r6,r0,11
    SHR r7,r2,r6
    ADDI r6,r0,544
    SLTU r6,r7,r6
    BEQ r6,r0,str_range
    ADDI r6,r0,27
    BEQ r7,r6,str_range
    ADDI r5,r0,1
    ADDI r4,r0,1
    ADDI r3,r0,0
    ADDI r6,r0,128
    SLTU r6,r2,r6
    BNE r6,r0,str_encode
    ADDI r4,r0,2
    ADDI r3,r0,192
    BEQ r7,r0,str_encode
    ADDI r4,r0,3
    ADDI r3,r0,224
    ADDI r6,r0,32
    SLTU r6,r7,r6
    BNE r6,r0,str_encode
    ADDI r4,r0,4
    ADDI r3,r0,240
    ADDI r5,r0,2
str_encode:
    JAL r13,str_alloc
    ADDI r6,r0,6
    ADDI r8,r0,63
    ADD r7,r1,r4
    ADDI r7,r7,-1
str_encode_tail:
    BEQ r7,r1,str_lead
    AND r9,r2,r8
    ADDI r9,r9,128
    SB r9,r7,0
    ADDI r7,r7,-1
    SHR r2,r2,r6
    JAL r0,str_encode_tail
str_lead:
    OR r2,r2,r3
    SB r2,r1,0
    JAL r0,str_ok

str_number:
    BEQ r1,r0,str_range
    LWU r2,r1,-8
    ADD r2,r2,r1
    ADDI r3,r0,10
    ADDI r4,r0,0
    ADDI r5,r0,0
    ADDI r6,r0,1
    ADDI r7,r0,63
    SHL r6,r6,r7
    LBU r8,r1,0
    ADDI r9,r0,45
    BNE r8,r9,str_positive
    ADDI r4,r0,1
    JAL r0,str_sign
str_positive:
    ADDI r6,r6,1
    ADDI r9,r0,43
    BNE r8,r9,str_parse
str_sign:
    ADDI r1,r1,1
    BEQ r1,r2,str_range
str_parse:
    DIV r7,r6,r3
str_parse_digit:
    LBU r8,r1,0
    ADDI r8,r8,-48
    SLTU r9,r8,r3
    BEQ r9,r0,str_range
    SLT r9,r5,r7
    BNE r9,r0,str_range
    MUL r5,r5,r3
    ADD r9,r6,r8
    SLT r9,r5,r9
    BNE r9,r0,str_range
    SUB r5,r5,r8
    ADDI r1,r1,1
    BNE r1,r2,str_parse_digit
    ADDI r1,r5,0
    BNE r4,r0,str_ok
    SUB r1,r0,r5
    JAL r0,str_ok

str_decimal:
    ADDI r2,r0,10
    SLT r3,r1,r0
    BNE r3,r0,str_magnitude
    SUB r1,r0,r1
str_magnitude:
    ADDI r6,r1,0
    ADDI r4,r3,0
str_count:
    ADDI r4,r4,1
    DIV r1,r1,r2
    BNE r1,r0,str_count
    ADDI r5,r4,0
    JAL r13,str_alloc
    ADD r7,r1,r4
str_digit:
    REM r8,r6,r2
    SUB r8,r0,r8
    ADDI r8,r8,48
    ADDI r7,r7,-1
    SB r8,r7,0
    DIV r6,r6,r2
    BNE r6,r0,str_digit
    BEQ r3,r0,str_ok
    ADDI r8,r0,45
    SB r8,r1,0
    JAL r0,str_ok

str_print:
    BEQ r1,r0,str_zero
    ADDI r3,r1,0
    LWU r4,r1,-8
    ADD r4,r4,r1
str_chunk:
    ADDI r5,r3,120
    SLTU r6,r5,r4
    BNE r6,r0,str_boundary
    ADDI r5,r4,0
    JAL r0,str_write
str_boundary:
    LBU r6,r5,0
    ADDI r6,r6,-128
    ADDI r7,r0,64
    SLTU r6,r6,r7
    BEQ r6,r0,str_write
    ADDI r5,r5,-1
    JAL r0,str_boundary
str_write:
    ADDI r1,r3,0
    SUB r2,r5,r3
    ADDI r3,r5,0
    SVC 1
    BNE r3,r4,str_chunk
str_zero:
    ADDI r1,r0,0
str_ok:
    ADDI r11,r0,0
    JALR r0,r14,0
str_no_memory:
    ADDI r11,r0,4
    JAL r0,str_error
str_range:
    ADDI r11,r0,2
str_error:
    ADDI r1,r0,0
    JALR r0,r14,0
