vm_alloc:
    ADDI r2,r0,0
    JAL r0,vm_size
managed_alloc:
    ADDI r2,r0,32
    SHR r2,r10,r2
    ADDI r3,r0,31
    SHR r3,r2,r3
    BNE r3,r0,vm_full
    ADDI r2,r2,1
    ADDI r3,r0,31
    SHR r4,r2,r3
    BNE r4,r0,vm_full
    ADDI r4,r0,1
    SHL r4,r4,r3
    OR r2,r2,r4
    ADDI r4,r1,-16
    BNE r4,r0,vm_size
    ADDI r7,r0,32
    SHL r3,r10,r7
    SHR r3,r3,r7
managed_slot:
    BEQ r3,r0,vm_size
    LWU r4,r3,8
    BNE r4,r0,managed_next
    LWU r4,r3,12
    BEQ r4,r0,managed_next
    LWU r4,r3,4
    JAL r0,vm_init
managed_next:
    LWU r3,r3,0
    JAL r0,managed_slot
vm_named:
    ADDI r9,r0,1
    JAL r0,vm_name
vm_address:
    ADDI r2,r0,0
    ADDI r9,r0,0
vm_name:
    ADDI r11,r0,3
    BEQ r1,r0,vm_error
    ADDI r8,r0,32
    SHL r3,r10,r8
    SHR r3,r3,r8
    LWU r6,r1,-8
vm_name_next:
    BEQ r3,r0,vm_name_missing
    LWU r4,r3,8
    BEQ r4,r0,vm_name_skip
    LWU r4,r3,12
    BEQ r4,r0,vm_name_skip
    ADDI r8,r0,31
    SHR r5,r4,r8
    BNE r5,r0,vm_name_skip
    LWU r5,r4,-8
    BNE r5,r6,vm_name_skip
vm_name_match:
    BEQ r5,r0,vm_name_found
    ADDI r5,r5,-1
    ADD r7,r4,r5
    LBU r7,r7,0
    ADD r8,r1,r5
    LBU r8,r8,0
    BEQ r7,r8,vm_name_match
vm_name_skip:
    LWU r3,r3,0
    JAL r0,vm_name_next
vm_name_found:
    ADDI r11,r0,6
    BNE r9,r0,vm_error
    ADDI r1,r3,16
    JAL r0,vm_success
vm_name_missing:
    BEQ r9,r0,vm_error
    ADDI r3,r1,0
    ADDI r1,r2,0
    ADDI r2,r3,0
vm_size:
    ADDI r3,r1,-1
    ADDI r4,r0,1
    ADDI r5,r0,19
    SHL r4,r4,r5
    SLTU r5,r3,r4
    BEQ r5,r0,vm_full
    ADDI r11,r0,0
    ADDI r8,r0,0
    ADDI r7,r0,32
    SHL r3,r10,r7
    SHR r3,r3,r7
vm_space:
    BEQ r3,r0,vm_grow
    LD r5,r3,8
    BNE r5,r0,vm_next
    LWU r4,r3,4
vm_join:
    LWU r6,r3,0
    BEQ r6,r0,vm_fit
    LD r5,r6,8
    BNE r5,r0,vm_fit
    LWU r7,r6,4
    ADDI r5,r6,16
    ADD r5,r5,r7
    BNE r5,r3,vm_fit
    ADDI r4,r4,16
    ADD r4,r4,r7
    ADDI r3,r6,0
    JAL r0,vm_join
vm_fit:
    SLTU r5,r4,r1
    BEQ r5,r0,vm_reuse
    BNE r8,r0,vm_next
    ADDI r5,r3,16
    ADD r5,r5,r4
    BNE r5,r12,vm_next
    ADDI r11,r3,0
vm_next:
    ADDI r8,r3,0
    LWU r3,r3,0
    JAL r0,vm_space
vm_reuse:
    ADDI r11,r1,7
    ADDI r5,r0,-8
    AND r11,r11,r5
    SUB r6,r4,r11
    ADDI r5,r0,24
    SLTU r5,r6,r5
    ADDI r7,r3,0
    BNE r5,r0,vm_record
    ADDI r6,r6,-16
    ADDI r7,r3,16
    ADD r7,r7,r11
    SW r3,r7,0
    SW r6,r7,4
    SD r0,r7,8
    ADDI r4,r11,0
vm_record:
    SW r4,r3,4
    BEQ r8,r0,vm_head
    SW r7,r8,0
    JAL r0,vm_init
vm_grow:
    ADDI r4,r1,7
    ADDI r5,r0,-8
    AND r4,r4,r5
    ADDI r3,r11,0
    BNE r3,r0,vm_limit
    ADDI r3,r12,0
vm_limit:
    ADDI r5,r3,16
    ADD r5,r5,r4
    SLTU r6,r15,r5
    BNE r6,r0,vm_full
    BNE r11,r0,vm_extend
    SW r10,r3,0
vm_extend:
    SW r4,r3,4
    ADDI r12,r5,0
    ADDI r7,r3,0
vm_head:
    ADDI r5,r0,32
    SHR r10,r10,r5
    SHL r10,r10,r5
    OR r10,r10,r7
vm_init:
    SW r1,r3,8
    SW r2,r3,12
    ADDI r5,r0,31
    SHR r5,r2,r5
    ADDI r7,r0,32
    SHL r5,r5,r7
    ADD r10,r10,r5
    ADDI r1,r3,16
    ADD r5,r1,r4
vm_zero:
    ADDI r5,r5,-8
    SD r0,r5,0
    BNE r5,r1,vm_zero
    JAL r0,vm_success
vm_full:
    ADDI r11,r0,4
    JAL r0,vm_error

vm_free:
    ADDI r7,r0,-1
    JAL r0,vm_release
managed_free:
    ADDI r11,r0,3
    LWU r3,r1,-4
    ADDI r4,r0,31
    SHR r3,r3,r4
    BEQ r3,r0,vm_error
    LWU r3,r1,-8
    BEQ r3,r0,vm_error
    ADDI r3,r3,-16
    BNE r3,r0,managed_release
    SW r0,r1,-8
    JAL r0,vm_freed
managed_release:
    SD r0,r1,-8
vm_freed:
    ADDI r1,r0,0
    JAL r0,vm_success
vm_release:
    ADDI r11,r0,3
    JAL r0,vm_find
vm_readU8:
    ADDI r7,r0,0
    JAL r0,vm_check
vm_writeU8:
    ADDI r7,r0,1
    JAL r0,vm_check
vm_readU32:
    ADDI r7,r0,2
    JAL r0,vm_check
vm_writeU32:
    ADDI r7,r0,3
vm_check:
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
vm_find:
    ADDI r9,r0,32
    SHL r3,r10,r9
    SHR r3,r3,r9
vm_scan:
    BEQ r3,r0,vm_error
    ADDI r4,r3,16
    SUB r4,r1,r4
    LWU r5,r3,8
    SLTU r6,r4,r5
    BNE r6,r0,vm_found
    LWU r3,r3,0
    JAL r0,vm_scan
vm_found:
    LWU r8,r3,12
    ADDI r9,r0,31
    SHR r8,r8,r9
    BNE r8,r0,vm_error
    BEQ r7,r0,vm_read
    SLT r6,r7,r0
    BNE r6,r0,vm_delete
    ADDI r6,r7,-1
    BNE r6,r0,vm_word
    ADDI r11,r0,2
    ADDI r5,r0,256
    SLTU r6,r2,r5
    BEQ r6,r0,vm_error
    SB r2,r1,0
vm_read:
    LBU r1,r1,0
    JAL r0,vm_success
vm_word:
    ADDI r4,r4,4
    SLTU r6,r5,r4
    BNE r6,r0,vm_error
    ADDI r11,r0,3
    ADDI r6,r0,3
    AND r6,r1,r6
    BNE r6,r0,vm_error
    ADDI r7,r7,-2
    BEQ r7,r0,vm_read_word
    SW r2,r1,0
vm_read_word:
    LWU r1,r1,0
    JAL r0,vm_success
vm_delete:
    BNE r4,r0,vm_error
    SD r0,r3,8
    JAL r0,vm_freed
vm_success:
    ADDI r11,r0,0
    JALR r0,r14,0
vm_error:
    ADDI r1,r0,0
    JALR r0,r14,0

fs_read:
    ADDI r9,r0,3
    JAL r0,fs_range
fs_write:
    ADDI r9,r0,4
    JAL r0,fs_range
vm_range:
    ADDI r9,r0,0
fs_range:
    ADDI r11,r0,1
    ADDI r8,r0,32
    SHL r5,r10,r8
    SHR r5,r5,r8
fs_scan:
    BEQ r5,r0,vm_error
    ADDI r6,r5,16
    SUB r6,r3,r6
    LWU r7,r5,8
    SLTU r8,r6,r7
    BNE r8,r0,fs_found
    LWU r5,r5,0
    JAL r0,fs_scan
fs_found:
    SUB r7,r7,r6
    SLTU r8,r7,r4
    BNE r8,r0,vm_error
    LWU r8,r5,12
    ADDI r7,r0,31
    SHR r8,r8,r7
    BNE r8,r0,vm_error
    BEQ r9,r0,vm_success
    JAL r0,fs_path
fs_commit:
    ADDI r9,r0,5
    JAL r0,fs_path
fs_abort:
    ADDI r9,r0,6
fs_path:
    BEQ r1,r0,fs_invalid
    LWU r5,r1,-8
    ADDI r6,r0,255
    SLTU r6,r5,r6
    BEQ r6,r0,fs_invalid
fs_no_nul:
    ADDI r5,r5,-1
    ADD r6,r1,r5
    LBU r6,r6,0
    BEQ r6,r0,fs_invalid
    BNE r5,r0,fs_no_nul
    ADDI r9,r9,-3
    BEQ r9,r0,fs_get
    ADDI r9,r9,-1
    BEQ r9,r0,fs_put
    ADDI r9,r9,-1
    BEQ r9,r0,fs_publish
    SVC 6
    JAL r0,vm_success
fs_publish:
    SVC 5
    JAL r0,vm_success
fs_get:
    SVC 3
    JAL r0,vm_success
fs_put:
    SVC 4
    JAL r0,vm_success
fs_invalid:
    ADDI r1,r0,-1
    JAL r0,vm_success

mpm_call0:
    ADDI r6,r0,0
    JAL r0,mpm_invoke
mpm_call1:
    ADDI r6,r0,1
    JAL r0,mpm_invoke
mpm_call2:
    ADDI r6,r0,2
    JAL r0,mpm_invoke
mpm_call3:
    ADDI r6,r0,3
    JAL r0,mpm_invoke
mpm_call4:
    ADDI r6,r0,4
mpm_invoke:
    ADDI r7,r12,0
    ADDI r8,r15,0
    SVC 7
    BEQ r1,r0,vm_success
    SLT r6,r1,r0
    BNE r6,r0,mpm_error
    LWU r6,r1,-8
    ADD r12,r1,r6
    ADDI r12,r12,8
    ADDI r6,r0,-8
    AND r12,r12,r6
    JAL r0,vm_success
mpm_error:
    SUB r11,r0,r1
    JAL r0,vm_error

text_size:
    BEQ r1,r0,vm_success
    LWU r1,r1,-8
    JAL r0,vm_success
text_byteAt:
    BEQ r1,r0,text_out
    LWU r3,r1,-8
    SLTU r3,r2,r3
    BEQ r3,r0,text_out
    ADD r1,r1,r2
    LBU r1,r1,0
    JAL r0,vm_success
text_out:
    ADDI r1,r0,-1
    JAL r0,vm_success
