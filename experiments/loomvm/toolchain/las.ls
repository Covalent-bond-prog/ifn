import "assembler.ls" as asm;

asm.init();
asm.link("/data/input.asm");
return asm.save("/bin/output.exl");
