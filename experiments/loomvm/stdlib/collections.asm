vec_new:
    ADDI r4,r0,1
    ADDI r5,r0,16
    SHL r6,r4,r5
    SLTU r6,r6,r1
    BNE r6,r0,col_range
    ADDI r5,r0,8
    BEQ r1,r0,col_new
    ADDI r4,r1,0
    JAL r0,col_new
map_new:
    ADDI r4,r0,24576
    SLTU r4,r4,r1
    BNE r4,r0,col_range
    ADDI r4,r0,4
    ADDI r5,r0,16
    ADDI r6,r0,3
map_reserve:
    SLTU r7,r6,r1
    BEQ r7,r0,col_new
    ADD r4,r4,r4
    ADD r6,r6,r6
    JAL r0,map_reserve
col_new:
    JAL r13,col_enter
    ADDI r1,r0,16
    JAL r14,managed_alloc
    BNE r11,r0,col_leave
    LD r4,r15,0
    LD r5,r15,8
    SW r4,r1,4
    SW r5,r1,12
    SD r1,r15,16
    MUL r1,r4,r5
    JAL r14,managed_alloc
    LD r3,r15,16
    BNE r11,r0,col_rollback
    SW r1,r3,8
    LWU r2,r3,-4
    ADDI r4,r0,32
    SHL r2,r2,r4
    OR r1,r2,r3
    JAL r0,col_leave
col_rollback:
    ADDI r1,r3,0
    JAL r14,managed_free
    ADDI r11,r0,4
    JAL r0,col_leave

col_enter:
    ADDI r7,r15,-32
    SLT r8,r7,r12
    BNE r8,r0,col_full
    ADDI r15,r7,0
    SD r4,r15,0
    SD r5,r15,8
    SD r3,r15,16
    SD r14,r15,24
    JALR r0,r13,0
col_leave:
    LD r14,r15,24
    ADDI r15,r15,32
    JALR r0,r14,0

vec_check:
    ADDI r9,r0,8
    JAL r0,col_check
map_check:
    ADDI r9,r0,16
col_check:
    SLT r4,r1,r0
    BEQ r4,r0,col_address
    ADDI r4,r0,32
    SHR r5,r1,r4
    SHL r1,r1,r4
    SHR r1,r1,r4
    ADDI r6,r0,7
    AND r6,r1,r6
    BNE r6,r0,col_address
    ADDI r6,r0,656
    SLTU r6,r1,r6
    BNE r6,r0,col_address
    ADDI r6,r1,16
    SLTU r6,r12,r6
    BNE r6,r0,col_address
    LWU r6,r1,-4
    BNE r6,r5,col_address
    LWU r6,r1,-8
    ADDI r7,r0,16
    BNE r6,r7,col_address
    LWU r6,r1,12
    BNE r6,r9,col_address
    LWU r4,r1,0
    LWU r5,r1,4
    LWU r6,r1,8
    JALR r0,r13,0
vec_length:
    JAL r13,vec_check
    JAL r0,col_length
map_length:
    JAL r13,map_check
col_length:
    ADDI r1,r4,0
    JAL r0,col_ok
vec_free:
    JAL r13,vec_check
    JAL r0,col_free
map_free:
    JAL r13,map_check
col_free:
    ADDI r8,r1,0
    ADDI r1,r6,0
    ADDI r9,r14,0
    JAL r14,managed_free
    ADDI r14,r9,0
    BNE r11,r0,col_error
    ADDI r1,r8,0
    JAL r0,managed_free

vec_get:
    JAL r13,vec_check
    JAL r13,vec_index
    LD r1,r6,0
    JAL r0,col_ok
vec_set:
    JAL r13,vec_check
    JAL r13,vec_index
    SD r3,r6,0
    ADDI r1,r3,0
    JAL r0,col_ok
vec_index:
    SLTU r7,r2,r4
    BEQ r7,r0,col_oob
    ADDI r7,r0,3
    SHL r7,r2,r7
    ADD r6,r6,r7
    JALR r0,r13,0
vec_pop:
    JAL r13,vec_check
    BEQ r4,r0,col_oob
    ADDI r4,r4,-1
    SW r4,r1,0
    ADDI r7,r0,3
    SHL r4,r4,r7
    ADD r6,r6,r4
    LD r1,r6,0
    JAL r0,col_ok
vec_push:
    JAL r13,vec_check
    BEQ r4,r5,col_grow
vec_append:
    ADDI r7,r0,3
    SHL r7,r4,r7
    ADD r6,r6,r7
    SD r2,r6,0
    ADDI r4,r4,1
    SW r4,r1,0
    ADDI r1,r4,0
    JAL r0,col_ok

map_has:
    JAL r13,map_check
    JAL r13,map_find
    ADDI r1,r6,0
    JAL r0,col_ok
map_get:
    JAL r13,map_check
    JAL r13,map_find
    BEQ r6,r0,col_oob
    LD r1,r5,8
    JAL r0,col_ok
map_set:
    JAL r13,map_check
map_store:
    JAL r13,map_find
    BNE r6,r0,map_update
    LWU r7,r1,4
    ADDI r8,r0,2
    SHR r8,r7,r8
    SUB r7,r7,r8
    LWU r8,r1,0
    BEQ r8,r7,col_grow
    ADDI r8,r8,1
    SW r8,r1,0
    ADDI r7,r2,1
    SW r7,r5,0
    SW r4,r5,4
map_update:
    SD r3,r5,8
    ADDI r1,r3,0
    JAL r0,col_ok

map_find:
    ADDI r4,r0,0
    BEQ r2,r0,map_hashed
    ADDI r5,r2,0
    LWU r6,r2,-8
    ADD r6,r6,r2
    ADDI r7,r0,31
map_hash:
    LBU r8,r5,0
    MUL r4,r4,r7
    ADD r4,r4,r8
    ADDI r5,r5,1
    BNE r5,r6,map_hash
    ADDI r7,r0,32
    SHL r4,r4,r7
    SHR r4,r4,r7
map_hashed:
    LWU r5,r1,4
    ADDI r5,r5,-1
    AND r5,r5,r4
    ADDI r6,r0,4
    SHL r5,r5,r6
    LWU r6,r1,8
    ADD r5,r5,r6
map_probe:
    LWU r6,r5,0
    BEQ r6,r0,map_result
    ADDI r6,r6,-1
    BEQ r6,r2,map_found
    BEQ r6,r0,map_next
    BEQ r2,r0,map_next
    LWU r7,r5,4
    BNE r7,r4,map_next
    LWU r7,r6,-8
    LWU r8,r2,-8
    BNE r7,r8,map_next
    ADD r8,r2,r8
    ADDI r7,r2,0
map_bytes:
    LBU r9,r6,0
    LBU r11,r7,0
    BNE r9,r11,map_next
    ADDI r6,r6,1
    ADDI r7,r7,1
    BNE r7,r8,map_bytes
map_found:
    ADDI r6,r0,1
map_result:
    JALR r0,r13,0
map_next:
    ADDI r5,r5,16
    LWU r6,r1,8
    LWU r7,r1,4
    ADDI r8,r0,4
    SHL r7,r7,r8
    ADD r7,r7,r6
    BNE r5,r7,map_probe
    ADDI r5,r6,0
    JAL r0,map_probe

map_delete:
    JAL r13,map_check
    JAL r13,map_find
    BEQ r6,r0,col_zero
    LWU r2,r1,4
    ADDI r8,r0,4
    ADDI r2,r2,-1
    SHL r2,r2,r8
    LWU r3,r1,8
    SUB r5,r5,r3
    ADDI r4,r5,0
map_shift:
    ADDI r5,r5,16
    AND r5,r5,r2
    ADD r6,r3,r5
    LWU r7,r6,0
    BEQ r7,r0,map_clear
    LWU r7,r6,4
    SHL r7,r7,r8
    SUB r9,r4,r7
    AND r9,r9,r2
    SUB r11,r5,r7
    AND r11,r11,r2
    SLTU r9,r9,r11
    BEQ r9,r0,map_shift
    ADD r9,r3,r4
    LD r11,r6,0
    SD r11,r9,0
    LD r11,r6,8
    SD r11,r9,8
    ADDI r4,r5,0
    JAL r0,map_shift
map_clear:
    ADD r4,r3,r4
    SD r0,r4,0
    SD r0,r4,8
    LWU r4,r1,0
    ADDI r4,r4,-1
    SW r4,r1,0
    ADDI r1,r0,1
    JAL r0,col_ok

col_grow:
    ADDI r4,r1,0
    ADDI r5,r2,0
    JAL r13,col_enter
    LWU r6,r1,4
    LWU r7,r1,12
    MUL r1,r6,r7
    ADD r1,r1,r1
    JAL r14,managed_alloc
    BNE r11,r0,col_leave
    LD r4,r15,0
    LWU r2,r4,8
    LWU r3,r4,4
    LWU r5,r4,12
    MUL r3,r3,r5
    ADD r4,r3,r3
    ADD r3,r2,r3
    ADDI r6,r0,16
    BEQ r5,r6,map_rehash
    ADDI r5,r1,0
vec_copy:
    LD r6,r2,0
    SD r6,r5,0
    ADDI r2,r2,8
    ADDI r5,r5,8
    BNE r2,r3,vec_copy
    JAL r0,col_publish
map_rehash:
    ADDI r4,r4,-16
    ADDI r5,r0,4
map_reinsert:
    LWU r6,r2,0
    BEQ r6,r0,map_advance
    LWU r6,r2,4
    SHL r6,r6,r5
map_seek:
    AND r6,r6,r4
    ADD r7,r1,r6
    LWU r8,r7,0
    BEQ r8,r0,map_relocate
    ADDI r6,r6,16
    JAL r0,map_seek
map_relocate:
    LD r8,r2,0
    SD r8,r7,0
    LD r8,r2,8
    SD r8,r7,8
map_advance:
    ADDI r2,r2,16
    BNE r2,r3,map_reinsert
col_publish:
    LD r4,r15,0
    LWU r2,r4,4
    ADD r2,r2,r2
    SW r2,r4,4
    LWU r2,r4,8
    SW r1,r4,8
    ADDI r1,r2,0
    JAL r14,managed_free
    BNE r11,r0,col_leave
    LD r1,r15,0
    LD r2,r15,8
    LD r3,r15,16
    LD r14,r15,24
    ADDI r15,r15,32
    LWU r4,r1,0
    LWU r6,r1,8
    LWU r7,r1,12
    ADDI r8,r0,8
    BEQ r7,r8,vec_append
    JAL r0,map_store

col_zero:
    ADDI r1,r0,0
col_ok:
    ADDI r11,r0,0
    JALR r0,r14,0
col_full:
    ADDI r11,r0,4
    JAL r0,col_error
col_range:
    ADDI r11,r0,2
    JAL r0,col_error
col_oob:
    ADDI r11,r0,1
    JAL r0,col_error
col_address:
    ADDI r11,r0,3
col_error:
    ADDI r1,r0,0
    JALR r0,r14,0
