final class LoomMemory {
    private LoomMemory() {}

    static String assembly() {
        return """
                vm_alloc:
                    ADDI r11,r0,4
                    ADDI r3,r1,-1
                    ADDI r4,r0,32767
                    SLTU r5,r3,r4
                    BEQ r5,r0,vm_error
                    ADDI r3,r10,0
                vm_find_space:
                    BEQ r3,r0,vm_grow
                    LHU r5,r3,6
                    BNE r5,r0,vm_next_space
                    LHU r4,r3,4
                    SLTU r5,r4,r1
                    BEQ r5,r0,vm_init
                vm_next_space:
                    LWU r3,r3,0
                    JAL r0,vm_find_space
                vm_grow:
                    ADDI r4,r1,7
                    ADDI r5,r0,-8
                    AND r4,r4,r5
                    ADDI r3,r12,0
                    ADDI r5,r3,8
                    ADD r5,r5,r4
                    SLTU r6,r15,r5
                    BNE r6,r0,vm_error
                    SW r10,r3,0
                    SH r4,r3,4
                    ADDI r10,r3,0
                    ADDI r12,r5,0
                vm_init:
                    SH r1,r3,6
                    ADDI r1,r3,8
                    ADD r5,r1,r4
                vm_zero:
                    ADDI r5,r5,-8
                    SD r0,r5,0
                    BNE r5,r1,vm_zero
                    JAL r0,vm_success

                vm_free:
                    ADDI r11,r0,3
                    ADDI r7,r0,-1
                    JAL r0,vm_find_block
                vm_readU8:
                    ADDI r7,r0,0
                    JAL r0,vm_address
                vm_writeU8:
                    ADDI r7,r0,1
                vm_address:
                    ADDI r11,r0,3
                    ADDI r3,r0,640
                    SLT r4,r1,r3
                    BNE r4,r0,vm_error
                    ADDI r3,r0,-1
                    ADDI r4,r0,33
                    SHR r3,r3,r4
                    SLTU r4,r1,r3
                    BEQ r4,r0,vm_error
                    ADDI r11,r0,1
                vm_find_block:
                    ADDI r3,r10,0
                vm_scan:
                    BEQ r3,r0,vm_error
                    ADDI r4,r3,8
                    SUB r4,r1,r4
                    LHU r5,r3,6
                    SLTU r6,r4,r5
                    BNE r6,r0,vm_found
                    LWU r3,r3,0
                    JAL r0,vm_scan
                vm_found:
                    BEQ r7,r0,vm_read
                    SLT r6,r7,r0
                    BNE r6,r0,vm_release
                    ADDI r11,r0,2
                    ADDI r5,r0,256
                    SLTU r6,r2,r5
                    BEQ r6,r0,vm_error
                    SB r2,r1,0
                vm_read:
                    LBU r1,r1,0
                    JAL r0,vm_success
                vm_release:
                    BNE r4,r0,vm_error
                    SH r0,r3,6
                    ADDI r1,r0,0
                vm_success:
                    ADDI r11,r0,0
                    JALR r0,r14,0
                vm_error:
                    ADDI r1,r0,0
                    JALR r0,r14,0
                """;
    }
}
