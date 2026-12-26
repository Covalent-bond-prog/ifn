    ADDI r1, r0, 640
    ADDI r2, r0, 120
    SVC 2
    SLT r3, r1, r0
    BNE r3, r0, done
    ADDI r9, r1, 0
    BEQ r1, r0, finish
    ADDI r2, r1, 0
    ADDI r1, r0, 640
    SVC 1
finish:
    ADDI r1, r0, 640
    ADDI r2, r0, 1
    ADDI r3, r0, 10
    SB r3, r1, 0
    SVC 1
    ADDI r1, r9, 0
done:
    SVC 0
