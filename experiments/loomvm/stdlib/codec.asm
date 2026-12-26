text_decode:
    BEQ r2,r0,str_decode
    ADDI r3,r1,0
    ADDI r4,r2,0
    ADDI r13,r14,0
    JAL r14,vm_range
    ADDI r14,r13,0
    BEQ r11,r0,str_decode
    JALR r0,r14,0
text_encode:
    BEQ r1,r0,vm_success
    ADDI r3,r2,0
    LWU r4,r1,-8
    ADDI r13,r14,0
    JAL r14,vm_range
    ADDI r14,r13,0
    BNE r11,r0,vm_error
    ADDI r5,r4,0
codec_copy:
    ADDI r5,r5,-1
    ADD r6,r1,r5
    LBU r6,r6,0
    ADD r7,r3,r5
    SB r6,r7,0
    BNE r5,r0,codec_copy
    ADDI r1,r4,0
    JAL r0,vm_success
