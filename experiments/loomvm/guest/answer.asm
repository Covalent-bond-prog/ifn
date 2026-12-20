    ADDI r1, r0, 6
    SD r1, r0, 640
    YIELD
    LD r1, r0, 640
    ADDI r2, r0, 7
    MUL r1, r1, r2
    SVC 0
