package ru.trolsoft.therat.arch.stm8

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import ru.trolsoft.compiler.generator.BinaryOutput
import ru.trolsoft.compiler.generator.Endian
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.therat.arch.ArgLabel
import ru.trolsoft.therat.arch.ArgNumber
import ru.trolsoft.therat.arch.AsmArg
import ru.trolsoft.therat.arch.AsmCompileException
import ru.trolsoft.therat.arch.stm8.STM8Cmd.*
import ru.trolsoft.therat.arch.stm8.ArgReg.*

class AssemblerTest {

    @Test fun `simple commands`() {
        compile(CCF) shouldBe 0x8C
        compile(HALT) shouldBe 0x8E
        compile(IRET) shouldBe 0x80
        compile(NOP) shouldBe 0x9D
        compile(RCF) shouldBe 0x98
        compile(RET) shouldBe 0x81
        compile(RETF) shouldBe 0x87
        compile(RIM) shouldBe 0x9A
        compile(RVF) shouldBe 0x9C
        compile(SIM) shouldBe 0x9B
        compile(TRAP) shouldBe 0x83
        compile(WFE) shouldBe 0x728F
        compile(WFI) shouldBe 0x8F
    }

    @Test fun `relative jumps`() {
        compile(CALLR, 0.toArg()) shouldBe 0xAD00
        compile(JRA, 0.toArg()) shouldBe 0x2000
        compile(JRC, 0.toArg()) shouldBe 0x2500
        compile(JREQ, 0.toArg()) shouldBe 0x2700
        compile(JRF, 0.toArg()) shouldBe 0x2100
        compile(JRH, 0.toArg()) shouldBe 0x902900
        compile(JRIH, 0.toArg()) shouldBe 0x902F00
        compile(JRIL, 0.toArg()) shouldBe 0x902E00
        compile(JRM, 0.toArg()) shouldBe 0x902D00
        compile(JRMI, 0.toArg()) shouldBe 0x2B00
        compile(JRNC, 0.toArg()) shouldBe 0x2400
        compile(JRNE, 0.toArg()) shouldBe 0x2600
        compile(JRNH, 0.toArg()) shouldBe 0x902800
        compile(JRNM, 0.toArg()) shouldBe 0x902C00
        compile(JRNV, 0.toArg()) shouldBe 0x2800
        compile(JRPL, 0.toArg()) shouldBe 0x2A00
        compile(JRSGE, 0.toArg()) shouldBe 0x2E00
        compile(JRSGT, 0.toArg()) shouldBe 0x2C00
        compile(JRSLE, 0.toArg()) shouldBe 0x2D00
        compile(JRSLT, 0.toArg()) shouldBe 0x2F00
        compile(JRT, 0.toArg()) shouldBe 0x2000
        compile(JRUGE, 0.toArg()) shouldBe 0x2400
        compile(JRUGT, 0.toArg()) shouldBe 0x2200
        compile(JRULE, 0.toArg()) shouldBe 0x2300
        compile(JRULT, 0.toArg()) shouldBe 0x2500
        compile(JRV, 0.toArg()) shouldBe 0x2900
    }

    @Test fun `alu commands`() {
        compile(ADC, A, 0x55.toImm()) shouldBe 0xA955
        compile(ADC, A, 0x10.toArg()) shouldBe 0xB910
        compile(ADC, A, 0x1000.toArg()) shouldBe 0xC91000
        compile(ADC, A, ArgAtX) shouldBe 0xF9
        compile(ADC, A, ArgOffX(0x10)) shouldBe 0xE910
        compile(ADC, A, ArgOffX(0x1000)) shouldBe 0xD91000
        compile(ADC, A, ArgAtY) shouldBe 0x90F9
        compile(ADC, A, ArgOffY(0x10)) shouldBe 0x90E910
        compile(ADC, A, ArgOffY(0x1000)) shouldBe 0x90D91000L
        compile(ADC, A, ArgOffSp(0x10)) shouldBe 0x1910
        compile(ADC, A, ArgIndirect(0x10)) shouldBe 0x92C910
        compile(ADC, A, ArgIndirect(0x1000)) shouldBe 0x72C91000
        compile(ADC, A, ArgIndirectX(0x10)) shouldBe 0x92D910
        compile(ADC, A, ArgIndirectX(0x1000)) shouldBe 0x72D91000
        compile(ADC, A, ArgIndirectY(0x10)) shouldBe 0x91D910
        compile(ADD, A, 0x55.toImm()) shouldBe 0xAB55
        compile(ADD, A, 0x10.toArg()) shouldBe 0xBB10
        compile(ADD, A, 0x1000.toArg()) shouldBe 0xCB1000
        compile(ADD, A, ArgAtX) shouldBe 0xFB
        compile(ADD, A, ArgOffX(0x10)) shouldBe 0xEB10
        compile(ADD, A, ArgOffX(0x1000)) shouldBe 0xDB1000
        compile(ADD, A, ArgAtY) shouldBe 0x90FB
        compile(ADD, A, ArgOffY(0x10)) shouldBe 0x90EB10
        compile(ADD, A, ArgOffY(0x1000)) shouldBe 0x90DB1000L
        compile(ADD, A, ArgOffSp(0x10)) shouldBe 0x1B10
        compile(ADD, A, ArgIndirect(0x10)) shouldBe 0x92CB10
        compile(ADD, A, ArgIndirect(0x1000)) shouldBe 0x72CB1000
        compile(ADD, A, ArgIndirectX(0x10)) shouldBe 0x92DB10
        compile(ADD, A, ArgIndirectX(0x1000)) shouldBe 0x72DB1000
        compile(ADD, A, ArgIndirectY(0x10)) shouldBe 0x91DB10
        compile(AND, A, 0x55.toImm()) shouldBe 0xA455
        compile(AND, A, 0x10.toArg()) shouldBe 0xB410
        compile(AND, A, 0x1000.toArg()) shouldBe 0xC41000
        compile(AND, A, ArgAtX) shouldBe 0xF4
        compile(AND, A, ArgOffX(0x10)) shouldBe 0xE410
        compile(AND, A, ArgOffX(0x1000)) shouldBe 0xD41000
        compile(AND, A, ArgAtY) shouldBe 0x90F4
        compile(AND, A, ArgOffY(0x10)) shouldBe 0x90E410
        compile(AND, A, ArgOffY(0x1000)) shouldBe 0x90D41000L
        compile(AND, A, ArgOffSp(0x10)) shouldBe 0x1410
        compile(AND, A, ArgIndirect(0x10)) shouldBe 0x92C410
        compile(AND, A, ArgIndirect(0x1000)) shouldBe 0x72C41000
        compile(AND, A, ArgIndirectX(0x10)) shouldBe 0x92D410
        compile(AND, A, ArgIndirectX(0x1000)) shouldBe 0x72D41000
        compile(AND, A, ArgIndirectY(0x10)) shouldBe 0x91D410
        compile(BCP, A, 0x55.toImm()) shouldBe 0xA555
        compile(BCP, A, 0x10.toArg()) shouldBe 0xB510
        compile(BCP, A, 0x1000.toArg()) shouldBe 0xC51000
        compile(BCP, A, ArgAtX) shouldBe 0xF5
        compile(BCP, A, ArgOffX(0x10)) shouldBe 0xE510
        compile(BCP, A, ArgOffX(0x1000)) shouldBe 0xD51000
        compile(BCP, A, ArgAtY) shouldBe 0x90F5
        compile(BCP, A, ArgOffY(0x10)) shouldBe 0x90E510
        compile(BCP, A, ArgOffY(0x1000)) shouldBe 0x90D51000L
        compile(BCP, A, ArgOffSp(0x10)) shouldBe 0x1510
        compile(BCP, A, ArgIndirect(0x10)) shouldBe 0x92C510
        compile(BCP, A, ArgIndirect(0x1000)) shouldBe 0x72C51000
        compile(BCP, A, ArgIndirectX(0x10)) shouldBe 0x92D510
        compile(BCP, A, ArgIndirectX(0x1000)) shouldBe 0x72D51000
        compile(BCP, A, ArgIndirectY(0x10)) shouldBe 0x91D510
        compile(CP, A, 0x55.toImm()) shouldBe 0xA155
        compile(CP, A, 0x10.toArg()) shouldBe 0xB110
        compile(CP, A, 0x1000.toArg()) shouldBe 0xC11000
        compile(CP, A, ArgAtX) shouldBe 0xF1
        compile(CP, A, ArgOffX(0x10)) shouldBe 0xE110
        compile(CP, A, ArgOffX(0x1000)) shouldBe 0xD11000
        compile(CP, A, ArgAtY) shouldBe 0x90F1
        compile(CP, A, ArgOffY(0x10)) shouldBe 0x90E110
        compile(CP, A, ArgOffY(0x1000)) shouldBe 0x90D11000L
        compile(CP, A, ArgOffSp(0x10)) shouldBe 0x1110
        compile(CP, A, ArgIndirect(0x10)) shouldBe 0x92C110
        compile(CP, A, ArgIndirect(0x1000)) shouldBe 0x72C11000
        compile(CP, A, ArgIndirectX(0x10)) shouldBe 0x92D110
        compile(CP, A, ArgIndirectX(0x1000)) shouldBe 0x72D11000
        compile(CP, A, ArgIndirectY(0x10)) shouldBe 0x91D110
        compile(OR, A, 0x55.toImm()) shouldBe 0xAA55
        compile(OR, A, 0x10.toArg()) shouldBe 0xBA10
        compile(OR, A, 0x1000.toArg()) shouldBe 0xCA1000
        compile(OR, A, ArgAtX) shouldBe 0xFA
        compile(OR, A, ArgOffX(0x10)) shouldBe 0xEA10
        compile(OR, A, ArgOffX(0x1000)) shouldBe 0xDA1000
        compile(OR, A, ArgAtY) shouldBe 0x90FA
        compile(OR, A, ArgOffY(0x10)) shouldBe 0x90EA10
        compile(OR, A, ArgOffY(0x1000)) shouldBe 0x90DA1000L
        compile(OR, A, ArgOffSp(0x10)) shouldBe 0x1A10
        compile(OR, A, ArgIndirect(0x10)) shouldBe 0x92CA10
        compile(OR, A, ArgIndirect(0x1000)) shouldBe 0x72CA1000
        compile(OR, A, ArgIndirectX(0x10)) shouldBe 0x92DA10
        compile(OR, A, ArgIndirectX(0x1000)) shouldBe 0x72DA1000
        compile(OR, A, ArgIndirectY(0x10)) shouldBe 0x91DA10
        compile(SBC, A, 0x55.toImm()) shouldBe 0xA255
        compile(SBC, A, 0x10.toArg()) shouldBe 0xB210
        compile(SBC, A, 0x1000.toArg()) shouldBe 0xC21000
        compile(SBC, A, ArgAtX) shouldBe 0xF2
        compile(SBC, A, ArgOffX(0x10)) shouldBe 0xE210
        compile(SBC, A, ArgOffX(0x1000)) shouldBe 0xD21000
        compile(SBC, A, ArgAtY) shouldBe 0x90F2
        compile(SBC, A, ArgOffY(0x10)) shouldBe 0x90E210
        compile(SBC, A, ArgOffY(0x1000)) shouldBe 0x90D21000L
        compile(SBC, A, ArgOffSp(0x10)) shouldBe 0x1210
        compile(SBC, A, ArgIndirect(0x10)) shouldBe 0x92C210
        compile(SBC, A, ArgIndirect(0x1000)) shouldBe 0x72C21000
        compile(SBC, A, ArgIndirectX(0x10)) shouldBe 0x92D210
        compile(SBC, A, ArgIndirectX(0x1000)) shouldBe 0x72D21000
        compile(SBC, A, ArgIndirectY(0x10)) shouldBe 0x91D210
        compile(SUB, A, 0x55.toImm()) shouldBe 0xA055
        compile(SUB, A, 0x10.toArg()) shouldBe 0xB010
        compile(SUB, A, 0x1000.toArg()) shouldBe 0xC01000
        compile(SUB, A, ArgAtX) shouldBe 0xF0
        compile(SUB, A, ArgOffX(0x10)) shouldBe 0xE010
        compile(SUB, A, ArgOffX(0x1000)) shouldBe 0xD01000
        compile(SUB, A, ArgAtY) shouldBe 0x90F0
        compile(SUB, A, ArgOffY(0x10)) shouldBe 0x90E010
        compile(SUB, A, ArgOffY(0x1000)) shouldBe 0x90D01000L
        compile(SUB, A, ArgOffSp(0x10)) shouldBe 0x1010
        compile(SUB, A, ArgIndirect(0x10)) shouldBe 0x92C010
        compile(SUB, A, ArgIndirect(0x1000)) shouldBe 0x72C01000
        compile(SUB, A, ArgIndirectX(0x10)) shouldBe 0x92D010
        compile(SUB, A, ArgIndirectX(0x1000)) shouldBe 0x72D01000
        compile(SUB, A, ArgIndirectY(0x10)) shouldBe 0x91D010
        compile(XOR, A, 0x55.toImm()) shouldBe 0xA855
        compile(XOR, A, 0x10.toArg()) shouldBe 0xB810
        compile(XOR, A, 0x1000.toArg()) shouldBe 0xC81000
        compile(XOR, A, ArgAtX) shouldBe 0xF8
        compile(XOR, A, ArgOffX(0x10)) shouldBe 0xE810
        compile(XOR, A, ArgOffX(0x1000)) shouldBe 0xD81000
        compile(XOR, A, ArgAtY) shouldBe 0x90F8
        compile(XOR, A, ArgOffY(0x10)) shouldBe 0x90E810
        compile(XOR, A, ArgOffY(0x1000)) shouldBe 0x90D81000L
        compile(XOR, A, ArgOffSp(0x10)) shouldBe 0x1810
        compile(XOR, A, ArgIndirect(0x10)) shouldBe 0x92C810
        compile(XOR, A, ArgIndirect(0x1000)) shouldBe 0x72C81000
        compile(XOR, A, ArgIndirectX(0x10)) shouldBe 0x92D810
        compile(XOR, A, ArgIndirectX(0x1000)) shouldBe 0x72D81000
        compile(XOR, A, ArgIndirectY(0x10)) shouldBe 0x91D810
    }

    @Test fun `ld commands`() {
        compile(LD, A, 0x55.toImm()) shouldBe 0xA655
        compile(LD, A, 0x10.toArg()) shouldBe 0xB610
        compile(LD, A, 0x1000.toArg()) shouldBe 0xC61000
        compile(LD, A, ArgAtX) shouldBe 0xF6
        compile(LD, A, ArgOffX(0x10)) shouldBe 0xE610
        compile(LD, A, ArgOffX(0x1000)) shouldBe 0xD61000
        compile(LD, A, ArgAtY) shouldBe 0x90F6
        compile(LD, A, ArgOffY(0x10)) shouldBe 0x90E610
        compile(LD, A, ArgOffY(0x1000)) shouldBe 0x90D61000L
        compile(LD, A, ArgOffSp(0x10)) shouldBe 0x7B10
        compile(LD, A, ArgIndirect(0x10)) shouldBe 0x92C610
        compile(LD, A, ArgIndirect(0x1000)) shouldBe 0x72C61000
        compile(LD, A, ArgIndirectX(0x10)) shouldBe 0x92D610
        compile(LD, A, ArgIndirectX(0x1000)) shouldBe 0x72D61000
        compile(LD, A, ArgIndirectY(0x10)) shouldBe 0x91D610
    }

    @Test fun `arith commands`() {
        compile(CLR, A) shouldBe 0x4F
        compile(CLR, 0x10.toArg()) shouldBe 0x3F10
        compile(CLR, 0x1000.toArg()) shouldBe 0x725F1000
        compile(CLR, ArgAtX) shouldBe 0x7F
        compile(CLR, ArgOffX(0x10)) shouldBe 0x6F10
        compile(CLR, ArgOffX(0x1000)) shouldBe 0x724F1000
        compile(CLR, ArgAtY) shouldBe 0x907F
        compile(CLR, ArgOffY(0x10)) shouldBe 0x906F10
        compile(CLR, ArgOffY(0x1000)) shouldBe 0x904F1000L
        compile(CLR, ArgOffSp(0x10)) shouldBe 0x0F10
        compile(CLR, ArgIndirect(0x10)) shouldBe 0x923F10
        compile(CLR, ArgIndirect(0x1000)) shouldBe 0x723F1000
        compile(CLR, ArgIndirectX(0x10)) shouldBe 0x926F10
        compile(CLR, ArgIndirectX(0x1000)) shouldBe 0x726F1000
        compile(CLR, ArgIndirectY(0x10)) shouldBe 0x916F10
        compile(CPL, A) shouldBe 0x43
        compile(CPL, 0x10.toArg()) shouldBe 0x3310
        compile(CPL, 0x1000.toArg()) shouldBe 0x72531000
        compile(CPL, ArgAtX) shouldBe 0x73
        compile(CPL, ArgOffX(0x10)) shouldBe 0x6310
        compile(CPL, ArgOffX(0x1000)) shouldBe 0x72431000
        compile(CPL, ArgAtY) shouldBe 0x9073
        compile(CPL, ArgOffY(0x10)) shouldBe 0x906310
        compile(CPL, ArgOffY(0x1000)) shouldBe 0x90431000L
        compile(CPL, ArgOffSp(0x10)) shouldBe 0x0310
        compile(CPL, ArgIndirect(0x10)) shouldBe 0x923310
        compile(CPL, ArgIndirect(0x1000)) shouldBe 0x72331000
        compile(CPL, ArgIndirectX(0x10)) shouldBe 0x926310
        compile(CPL, ArgIndirectX(0x1000)) shouldBe 0x72631000
        compile(CPL, ArgIndirectY(0x10)) shouldBe 0x916310
        compile(DEC, A) shouldBe 0x4A
        compile(DEC, 0x10.toArg()) shouldBe 0x3A10
        compile(DEC, 0x1000.toArg()) shouldBe 0x725A1000
        compile(DEC, ArgAtX) shouldBe 0x7A
        compile(DEC, ArgOffX(0x10)) shouldBe 0x6A10
        compile(DEC, ArgOffX(0x1000)) shouldBe 0x724A1000
        compile(DEC, ArgAtY) shouldBe 0x907A
        compile(DEC, ArgOffY(0x10)) shouldBe 0x906A10
        compile(DEC, ArgOffY(0x1000)) shouldBe 0x904A1000L
        compile(DEC, ArgOffSp(0x10)) shouldBe 0x0A10
        compile(DEC, ArgIndirect(0x10)) shouldBe 0x923A10
        compile(DEC, ArgIndirect(0x1000)) shouldBe 0x723A1000
        compile(DEC, ArgIndirectX(0x10)) shouldBe 0x926A10
        compile(DEC, ArgIndirectX(0x1000)) shouldBe 0x726A1000
        compile(DEC, ArgIndirectY(0x10)) shouldBe 0x916A10
        compile(INC, A) shouldBe 0x4C
        compile(INC, 0x10.toArg()) shouldBe 0x3C10
        compile(INC, 0x1000.toArg()) shouldBe 0x725C1000
        compile(INC, ArgAtX) shouldBe 0x7C
        compile(INC, ArgOffX(0x10)) shouldBe 0x6C10
        compile(INC, ArgOffX(0x1000)) shouldBe 0x724C1000
        compile(INC, ArgAtY) shouldBe 0x907C
        compile(INC, ArgOffY(0x10)) shouldBe 0x906C10
        compile(INC, ArgOffY(0x1000)) shouldBe 0x904C1000L
        compile(INC, ArgOffSp(0x10)) shouldBe 0x0C10
        compile(INC, ArgIndirect(0x10)) shouldBe 0x923C10
        compile(INC, ArgIndirect(0x1000)) shouldBe 0x723C1000
        compile(INC, ArgIndirectX(0x10)) shouldBe 0x926C10
        compile(INC, ArgIndirectX(0x1000)) shouldBe 0x726C1000
        compile(INC, ArgIndirectY(0x10)) shouldBe 0x916C10
        compile(NEG, A) shouldBe 0x40
        compile(NEG, 0x10.toArg()) shouldBe 0x3010
        compile(NEG, 0x1000.toArg()) shouldBe 0x72501000
        compile(NEG, ArgAtX) shouldBe 0x70
        compile(NEG, ArgOffX(0x10)) shouldBe 0x6010
        compile(NEG, ArgOffX(0x1000)) shouldBe 0x72401000
        compile(NEG, ArgAtY) shouldBe 0x9070
        compile(NEG, ArgOffY(0x10)) shouldBe 0x906010
        compile(NEG, ArgOffY(0x1000)) shouldBe 0x90401000L
        compile(NEG, ArgOffSp(0x10)) shouldBe 0x0010
        compile(NEG, ArgIndirect(0x10)) shouldBe 0x923010
        compile(NEG, ArgIndirect(0x1000)) shouldBe 0x72301000
        compile(NEG, ArgIndirectX(0x10)) shouldBe 0x926010
        compile(NEG, ArgIndirectX(0x1000)) shouldBe 0x72601000
        compile(NEG, ArgIndirectY(0x10)) shouldBe 0x916010
        compile(RLC, A) shouldBe 0x49
        compile(RLC, 0x10.toArg()) shouldBe 0x3910
        compile(RLC, 0x1000.toArg()) shouldBe 0x72591000
        compile(RLC, ArgAtX) shouldBe 0x79
        compile(RLC, ArgOffX(0x10)) shouldBe 0x6910
        compile(RLC, ArgOffX(0x1000)) shouldBe 0x72491000
        compile(RLC, ArgAtY) shouldBe 0x9079
        compile(RLC, ArgOffY(0x10)) shouldBe 0x906910
        compile(RLC, ArgOffY(0x1000)) shouldBe 0x90491000L
        compile(RLC, ArgOffSp(0x10)) shouldBe 0x0910
        compile(RLC, ArgIndirect(0x10)) shouldBe 0x923910
        compile(RLC, ArgIndirect(0x1000)) shouldBe 0x72391000
        compile(RLC, ArgIndirectX(0x10)) shouldBe 0x926910
        compile(RLC, ArgIndirectX(0x1000)) shouldBe 0x72691000
        compile(RLC, ArgIndirectY(0x10)) shouldBe 0x916910
        compile(RRC, A) shouldBe 0x46
        compile(RRC, 0x10.toArg()) shouldBe 0x3610
        compile(RRC, 0x1000.toArg()) shouldBe 0x72561000
        compile(RRC, ArgAtX) shouldBe 0x76
        compile(RRC, ArgOffX(0x10)) shouldBe 0x6610
        compile(RRC, ArgOffX(0x1000)) shouldBe 0x72461000
        compile(RRC, ArgAtY) shouldBe 0x9076
        compile(RRC, ArgOffY(0x10)) shouldBe 0x906610
        compile(RRC, ArgOffY(0x1000)) shouldBe 0x90461000L
        compile(RRC, ArgOffSp(0x10)) shouldBe 0x0610
        compile(RRC, ArgIndirect(0x10)) shouldBe 0x923610
        compile(RRC, ArgIndirect(0x1000)) shouldBe 0x72361000
        compile(RRC, ArgIndirectX(0x10)) shouldBe 0x926610
        compile(RRC, ArgIndirectX(0x1000)) shouldBe 0x72661000
        compile(RRC, ArgIndirectY(0x10)) shouldBe 0x916610
        compile(SLL, A) shouldBe 0x48
        compile(SLL, 0x10.toArg()) shouldBe 0x3810
        compile(SLL, 0x1000.toArg()) shouldBe 0x72581000
        compile(SLL, ArgAtX) shouldBe 0x78
        compile(SLL, ArgOffX(0x10)) shouldBe 0x6810
        compile(SLL, ArgOffX(0x1000)) shouldBe 0x72481000
        compile(SLL, ArgAtY) shouldBe 0x9078
        compile(SLL, ArgOffY(0x10)) shouldBe 0x906810
        compile(SLL, ArgOffY(0x1000)) shouldBe 0x90481000L
        compile(SLL, ArgOffSp(0x10)) shouldBe 0x0810
        compile(SLL, ArgIndirect(0x10)) shouldBe 0x923810
        compile(SLL, ArgIndirect(0x1000)) shouldBe 0x72381000
        compile(SLL, ArgIndirectX(0x10)) shouldBe 0x926810
        compile(SLL, ArgIndirectX(0x1000)) shouldBe 0x72681000
        compile(SLL, ArgIndirectY(0x10)) shouldBe 0x916810
        compile(SRA, A) shouldBe 0x47
        compile(SRA, 0x10.toArg()) shouldBe 0x3710
        compile(SRA, 0x1000.toArg()) shouldBe 0x72571000
        compile(SRA, ArgAtX) shouldBe 0x77
        compile(SRA, ArgOffX(0x10)) shouldBe 0x6710
        compile(SRA, ArgOffX(0x1000)) shouldBe 0x72471000
        compile(SRA, ArgAtY) shouldBe 0x9077
        compile(SRA, ArgOffY(0x10)) shouldBe 0x906710
        compile(SRA, ArgOffY(0x1000)) shouldBe 0x90471000L
        compile(SRA, ArgOffSp(0x10)) shouldBe 0x0710
        compile(SRA, ArgIndirect(0x10)) shouldBe 0x923710
        compile(SRA, ArgIndirect(0x1000)) shouldBe 0x72371000
        compile(SRA, ArgIndirectX(0x10)) shouldBe 0x926710
        compile(SRA, ArgIndirectX(0x1000)) shouldBe 0x72671000
        compile(SRA, ArgIndirectY(0x10)) shouldBe 0x916710
        compile(SRL, A) shouldBe 0x44
        compile(SRL, 0x10.toArg()) shouldBe 0x3410
        compile(SRL, 0x1000.toArg()) shouldBe 0x72541000
        compile(SRL, ArgAtX) shouldBe 0x74
        compile(SRL, ArgOffX(0x10)) shouldBe 0x6410
        compile(SRL, ArgOffX(0x1000)) shouldBe 0x72441000
        compile(SRL, ArgAtY) shouldBe 0x9074
        compile(SRL, ArgOffY(0x10)) shouldBe 0x906410
        compile(SRL, ArgOffY(0x1000)) shouldBe 0x90441000L
        compile(SRL, ArgOffSp(0x10)) shouldBe 0x0410
        compile(SRL, ArgIndirect(0x10)) shouldBe 0x923410
        compile(SRL, ArgIndirect(0x1000)) shouldBe 0x72341000
        compile(SRL, ArgIndirectX(0x10)) shouldBe 0x926410
        compile(SRL, ArgIndirectX(0x1000)) shouldBe 0x72641000
        compile(SRL, ArgIndirectY(0x10)) shouldBe 0x916410
        compile(SWAP, A) shouldBe 0x4E
        compile(SWAP, 0x10.toArg()) shouldBe 0x3E10
        compile(SWAP, 0x1000.toArg()) shouldBe 0x725E1000
        compile(SWAP, ArgAtX) shouldBe 0x7E
        compile(SWAP, ArgOffX(0x10)) shouldBe 0x6E10
        compile(SWAP, ArgOffX(0x1000)) shouldBe 0x724E1000
        compile(SWAP, ArgAtY) shouldBe 0x907E
        compile(SWAP, ArgOffY(0x10)) shouldBe 0x906E10
        compile(SWAP, ArgOffY(0x1000)) shouldBe 0x904E1000L
        compile(SWAP, ArgOffSp(0x10)) shouldBe 0x0E10
        compile(SWAP, ArgIndirect(0x10)) shouldBe 0x923E10
        compile(SWAP, ArgIndirect(0x1000)) shouldBe 0x723E1000
        compile(SWAP, ArgIndirectX(0x10)) shouldBe 0x926E10
        compile(SWAP, ArgIndirectX(0x1000)) shouldBe 0x726E1000
        compile(SWAP, ArgIndirectY(0x10)) shouldBe 0x916E10
        compile(TNZ, A) shouldBe 0x4D
        compile(TNZ, 0x10.toArg()) shouldBe 0x3D10
        compile(TNZ, 0x1000.toArg()) shouldBe 0x725D1000
        compile(TNZ, ArgAtX) shouldBe 0x7D
        compile(TNZ, ArgOffX(0x10)) shouldBe 0x6D10
        compile(TNZ, ArgOffX(0x1000)) shouldBe 0x724D1000
        compile(TNZ, ArgAtY) shouldBe 0x907D
        compile(TNZ, ArgOffY(0x10)) shouldBe 0x906D10
        compile(TNZ, ArgOffY(0x1000)) shouldBe 0x904D1000L
        compile(TNZ, ArgOffSp(0x10)) shouldBe 0x0D10
        compile(TNZ, ArgIndirect(0x10)) shouldBe 0x923D10
        compile(TNZ, ArgIndirect(0x1000)) shouldBe 0x723D1000
        compile(TNZ, ArgIndirectX(0x10)) shouldBe 0x926D10
        compile(TNZ, ArgIndirectX(0x1000)) shouldBe 0x726D1000
        compile(TNZ, ArgIndirectY(0x10)) shouldBe 0x916D10
    }

    @Test fun `word register commands`() {
        compile(CLRW, X) shouldBe 0x5F
        compile(CLRW, Y) shouldBe 0x905F
        compile(CPLW, X) shouldBe 0x53
        compile(CPLW, Y) shouldBe 0x9053
        compile(DECW, X) shouldBe 0x5A
        compile(DECW, Y) shouldBe 0x905A
        compile(INCW, X) shouldBe 0x5C
        compile(INCW, Y) shouldBe 0x905C
        compile(NEGW, X) shouldBe 0x50
        compile(NEGW, Y) shouldBe 0x9050
        compile(POPW, X) shouldBe 0x85
        compile(POPW, Y) shouldBe 0x9085
        compile(PUSHW, X) shouldBe 0x89
        compile(PUSHW, Y) shouldBe 0x9089
        compile(RLCW, X) shouldBe 0x59
        compile(RLCW, Y) shouldBe 0x9059
        compile(RRCW, X) shouldBe 0x56
        compile(RRCW, Y) shouldBe 0x9056
        compile(SLLW, X) shouldBe 0x58
        compile(SLLW, Y) shouldBe 0x9058
        compile(SLAW, X) shouldBe 0x58
        compile(SLAW, Y) shouldBe 0x9058
        compile(SRAW, X) shouldBe 0x57
        compile(SRAW, Y) shouldBe 0x9057
        compile(SRLW, X) shouldBe 0x54
        compile(SRLW, Y) shouldBe 0x9054
        compile(SWAPW, X) shouldBe 0x5E
        compile(SWAPW, Y) shouldBe 0x905E
        compile(TNZW, X) shouldBe 0x5D
        compile(TNZW, Y) shouldBe 0x905D
        compile(DIVW, X, Y) shouldBe 0x65
        compile(EXGW, X, Y) shouldBe 0x51
    }

    @Test fun `addw and subw commands`() {
        compile(ADDW, X, 0x1000.toImm()) shouldBe 0x1C1000
        compile(ADDW, X, 0x1000.toArg()) shouldBe 0x72BB1000
        compile(ADDW, X, ArgOffSp(0x10)) shouldBe 0x72FB10
        compile(ADDW, Y, 0x1000.toImm()) shouldBe 0x72A91000
        compile(ADDW, Y, 0x1000.toArg()) shouldBe 0x72B91000
        compile(ADDW, Y, ArgOffSp(0x10)) shouldBe 0x72F910
        compile(ADDW, SP, 0x9.toImm()) shouldBe 0x5B09
        compile(SUBW, X, 0x1000.toImm()) shouldBe 0x1D1000
        compile(SUBW, X, 0x1000.toArg()) shouldBe 0x72B01000
        compile(SUBW, X, ArgOffSp(0x10)) shouldBe 0x72F010
        compile(SUBW, Y, 0x1000.toImm()) shouldBe 0x72A21000
        compile(SUBW, Y, 0x1000.toArg()) shouldBe 0x72B21000
        compile(SUBW, Y, ArgOffSp(0x10)) shouldBe 0x72F210
        compile(SUBW, SP, 0x9.toImm()) shouldBe 0x5209
    }

    @Test fun `cpw command`() {
        compile(CPW, X, 0x55.toImm()) shouldBe 0xA30055
        compile(CPW, X, 0x10.toArg()) shouldBe 0xB310
        compile(CPW, X, 0x1000.toArg()) shouldBe 0xC31000
        compile(CPW, X, ArgAtY) shouldBe 0x90F3
        compile(CPW, X, ArgOffY(0x10)) shouldBe 0x90E310
        compile(CPW, X, ArgOffY(0x1000)) shouldBe 0x90D31000L
        compile(CPW, X, ArgOffSp(0x10)) shouldBe 0x1310
        compile(CPW, X, ArgIndirect(0x10)) shouldBe 0x92C310
        compile(CPW, X, ArgIndirect(0x1000)) shouldBe 0x72C31000
        compile(CPW, X, ArgIndirectY(0x10)) shouldBe 0x91D310
        compile(CPW, Y, 0x55.toImm()) shouldBe 0x90A30055L
        compile(CPW, Y, 0x10.toArg()) shouldBe 0x90B310
        compile(CPW, Y, 0x1000.toArg()) shouldBe 0x90C31000L
        compile(CPW, Y, ArgAtX) shouldBe 0xF3
        compile(CPW, Y, ArgOffX(0x10)) shouldBe 0xE310
        compile(CPW, Y, ArgOffX(0x1000)) shouldBe 0xD31000
        compile(CPW, Y, ArgIndirect(0x10)) shouldBe 0x91C310
        compile(CPW, Y, ArgIndirectX(0x10)) shouldBe 0x92D310
        compile(CPW, Y, ArgIndirectX(0x1000)) shouldBe 0x72D31000
    }

    @Test fun `ldw command`() {
        compile(LDW, X, 0x55aa.toImm()) shouldBe 0xAE55AA
        compile(LDW, X, 0x50.toArg()) shouldBe 0xBE50
        compile(LDW, X, 0x5000.toArg()) shouldBe 0xCE5000
        compile(LDW, X, ArgAtX) shouldBe 0xFE
        compile(LDW, X, ArgOffX(0x50)) shouldBe 0xEE50
        compile(LDW, X, ArgOffX(0x5000)) shouldBe 0xDE5000
        compile(LDW, X, ArgOffSp(0x50)) shouldBe 0x1E50
        compile(LDW, X, ArgIndirect(0x50)) shouldBe 0x92CE50
        compile(LDW, X, ArgIndirect(0x5000)) shouldBe 0x72CE5000
        compile(LDW, X, ArgIndirectX(0x50)) shouldBe 0x92DE50
        compile(LDW, X, ArgIndirectX(0x5000)) shouldBe 0x72DE5000
        compile(LDW, 0x50.toArg(), X) shouldBe 0xBF50
        compile(LDW, 0x5000.toArg(), X) shouldBe 0xCF5000
        compile(LDW, ArgAtX, Y) shouldBe 0xFF
        compile(LDW, ArgOffX(0x50), Y) shouldBe 0xEF50
        compile(LDW, ArgOffX(0x5000), Y) shouldBe 0xDF5000
        compile(LDW, ArgOffSp(0x50), X) shouldBe 0x1F50
        compile(LDW, ArgIndirect(0x50), X) shouldBe 0x92CF50
        compile(LDW, ArgIndirect(0x5000), X) shouldBe 0x72CF5000
        compile(LDW, ArgIndirectX(0x50), Y) shouldBe 0x92DF50
        compile(LDW, ArgIndirectX(0x5000), Y) shouldBe 0x72DF5000
        compile(LDW, Y, 0x55aa.toImm()) shouldBe 0x90AE55AAL
        compile(LDW, Y, 0x50.toArg()) shouldBe 0x90BE50
        compile(LDW, Y, 0x5000.toArg()) shouldBe 0x90CE5000L
        compile(LDW, Y, ArgAtY) shouldBe 0x90FE
        compile(LDW, Y, ArgOffY(0x50)) shouldBe 0x90EE50
        compile(LDW, Y, ArgOffY(0x5000)) shouldBe 0x90DE5000L
        compile(LDW, Y, ArgOffSp(0x50)) shouldBe 0x1650
        compile(LDW, Y, ArgIndirect(0x50)) shouldBe 0x91CE50
        compile(LDW, Y, ArgIndirectY(0x50)) shouldBe 0x91DE50
        compile(LDW, 0x50.toArg(), Y) shouldBe 0x90BF50
        compile(LDW, 0x5000.toArg(), Y) shouldBe 0x90CF5000L
        compile(LDW, ArgAtY, X) shouldBe 0x90FF
        compile(LDW, ArgOffY(0x50), X) shouldBe 0x90EF50
        compile(LDW, ArgOffY(0x5000), X) shouldBe 0x90DF5000L
        compile(LDW, ArgOffSp(0x50), Y) shouldBe 0x1750
        compile(LDW, ArgIndirect(0x50), Y) shouldBe 0x91CF50
        compile(LDW, ArgIndirectY(0x50), X) shouldBe 0x91DF50
        compile(LDW, Y, X) shouldBe 0x9093
        compile(LDW, X, Y) shouldBe 0x93
        compile(LDW, X, SP) shouldBe 0x96
        compile(LDW, SP, X) shouldBe 0x94
        compile(LDW, Y, SP) shouldBe 0x9096
        compile(LDW, SP, Y) shouldBe 0x9094
        compile(LDW, X, ArgIndirect(0x50)) shouldBe 0x92CE50
    }

    @Test fun `ldf command`() {
        compile(LDF, A, 0x123456.toArg()) shouldBe 0xBC123456L
        compile(LDF, A, ArgOffX(0x123456)) shouldBe 0xAF123456L
        compile(LDF, A, ArgOffY(0x123456)) shouldBe 0x90AF123456L
        compile(LDF, A, ArgIndirectX(0x1234, far = true)) shouldBe 0x92AF1234L
        compile(LDF, A, ArgIndirectY(0x1234, far = true)) shouldBe 0x91AF1234L
        compile(LDF, A, ArgIndirectFar(0x5000)) shouldBe 0x92BC5000L
        compile(LDF, 0x123456.toArg(), A) shouldBe 0xBD123456L
        compile(LDF, ArgOffX(0x123456), A) shouldBe 0xA7123456L
        compile(LDF, ArgOffY(0x123456), A) shouldBe 0x90A7123456L
        compile(LDF, ArgIndirectX(0x1234, far = true), A) shouldBe 0x92A71234L
        compile(LDF, ArgIndirectY(0x1234, far = true), A) shouldBe 0x91A71234L
        compile(LDF, ArgIndirectFar(0x5000), A) shouldBe 0x92BD5000L
    }

    @Test fun `far jumps and calls`() {
        compile(CALLF, 0x35aa00.toArg()) shouldBe 0x8D35AA00L
        compile(CALLF, ArgIndirectFar(0x2ffc)) shouldBe 0x928D2FFCL
        compile(JPF, 0x2ffffc.toArg()) shouldBe 0xAC2FFFFCL
        compile(JPF, ArgIndirectFar(0x2ffc)) shouldBe 0x92AC2FFCL
    }

    @Test fun `jumps and calls`() {
        compile(JP, 0x1000.toArg()) shouldBe 0xCC1000
        compile(JP, ArgAtX) shouldBe 0xFC
        compile(JP, ArgOffX(0x10)) shouldBe 0xEC10
        compile(JP, ArgOffX(0x1000)) shouldBe 0xDC1000
        compile(JP, ArgAtY) shouldBe 0x90FC
        compile(JP, ArgOffY(0x10)) shouldBe 0x90EC10
        compile(JP, ArgOffY(0x1000)) shouldBe 0x90DC1000L
        compile(JP, ArgIndirect(0x10)) shouldBe 0x92CC10
        compile(JP, ArgIndirect(0x1000)) shouldBe 0x72CC1000
        compile(JP, ArgIndirectX(0x10)) shouldBe 0x92DC10
        compile(JP, ArgIndirectX(0x1000)) shouldBe 0x72DC1000
        compile(JP, ArgIndirectY(0x10)) shouldBe 0x91DC10
        compile(CALL, 0x1000.toArg()) shouldBe 0xCD1000
        compile(CALL, ArgAtX) shouldBe 0xFD
        compile(CALL, ArgOffX(0x10)) shouldBe 0xED10
        compile(CALL, ArgOffX(0x1000)) shouldBe 0xDD1000
        compile(CALL, ArgAtY) shouldBe 0x90FD
        compile(CALL, ArgOffY(0x10)) shouldBe 0x90ED10
        compile(CALL, ArgOffY(0x1000)) shouldBe 0x90DD1000L
        compile(CALL, ArgIndirect(0x10)) shouldBe 0x92CD10
        compile(CALL, ArgIndirect(0x1000)) shouldBe 0x72CD1000
        compile(CALL, ArgIndirectX(0x10)) shouldBe 0x92DD10
        compile(CALL, ArgIndirectX(0x1000)) shouldBe 0x72DD1000
        compile(CALL, ArgIndirectY(0x10)) shouldBe 0x91DD10
    }

    @Test fun `bit commands`() {
        compile(BCCM, 0x1000.toArg(), 0x2.toImm()) shouldBe 0x90151000L
        compile(BCPL, 0x1000.toArg(), 0x2.toImm()) shouldBe 0x90141000L
        compile(BRES, 0x1000.toArg(), 0x2.toImm()) shouldBe 0x72151000
        compile(BSET, 0x1000.toArg(), 0x2.toImm()) shouldBe 0x72141000
        compile(BTJT, 0x1000.toArg(), 0x1.toImm(), 0.toArg()) shouldBe 0x7202100000L
        compile(BTJF, 0x1000.toArg(), 0x1.toImm(), 0.toArg()) shouldBe 0x7203100000L
    }

    @Test fun `mov command`() {
        compile(MOV, 0x8000.toArg(), 0xaa.toImm()) shouldBe 0x35AA8000
        compile(MOV, 0x80.toArg(), 0x10.toArg()) shouldBe 0x451080
        compile(MOV, 0x8000.toArg(), 0x1000.toArg()) shouldBe 0x5510008000L
    }

    @Test fun `push and pop commands`() {
        compile(PUSH, A) shouldBe 0x88
        compile(PUSH, CC) shouldBe 0x8A
        compile(PUSH, 0x10.toImm()) shouldBe 0x4B10
        compile(PUSH, 0x1000.toArg()) shouldBe 0x3B1000
        compile(POP, A) shouldBe 0x84
        compile(POP, CC) shouldBe 0x86
        compile(POP, 0x1000.toArg()) shouldBe 0x321000
    }

    @Test fun `exg mul div and rotate-accumulate commands`() {
        compile(EXG, A, XL) shouldBe 0x41
        compile(EXG, A, YL) shouldBe 0x61
        compile(EXG, A, 0x1000.toArg()) shouldBe 0x311000
        compile(MUL, X, A) shouldBe 0x42
        compile(MUL, Y, A) shouldBe 0x9042
        compile(DIV, X, A) shouldBe 0x62
        compile(DIV, Y, A) shouldBe 0x9062
        compile(RLWA, X, A) shouldBe 0x02
        compile(RLWA, Y, A) shouldBe 0x9002
        compile(RRWA, X, A) shouldBe 0x01
        compile(RRWA, Y, A) shouldBe 0x9001
    }

    @Test fun `scf and int commands`() {
        compile(SCF) shouldBe 0x99
        compile(INT, 0x35aa00.toArg()) shouldBe 0x8235AA00L
        compile(BREAK) shouldBe 0x8B
    }

    @Test fun `sla and slaw are aliases of sll and sllw`() {
        // naken_asm maps sla -> sll and slaw -> sllw at the parser level
        compile(SLA, A) shouldBe compile(SLL, A)
        compile(SLA, 0x10.toArg()) shouldBe compile(SLL, 0x10.toArg())
        compile(SLA, ArgOffX(0x1000)) shouldBe compile(SLL, ArgOffX(0x1000))
        compile(SLAW, X) shouldBe compile(SLLW, X)
        compile(SLAW, Y) shouldBe compile(SLLW, Y)
        compile(SLA, A) shouldBe 0x48
        compile(SLAW, X) shouldBe 0x58
    }

    @Test fun `ld store and half register forms`() {
        // ld $addr, A (table stm8.cpp, OP_* with dest memory / src A)
        compile(LD, 0x10.toArg(), A) shouldBe 0xB710
        compile(LD, 0x1000.toArg(), A) shouldBe 0xC71000
        compile(LD, ArgAtX, A) shouldBe 0xF7
        compile(LD, ArgOffX(0x10), A) shouldBe 0xE710
        compile(LD, ArgOffX(0x1000), A) shouldBe 0xD71000
        compile(LD, ArgAtY, A) shouldBe 0x90F7
        compile(LD, ArgOffY(0x10), A) shouldBe 0x90E710
        compile(LD, ArgOffY(0x1000), A) shouldBe 0x90D71000
        compile(LD, ArgOffSp(0x10), A) shouldBe 0x6B10
        compile(LD, ArgIndirect(0x10), A) shouldBe 0x92C710
        compile(LD, ArgIndirect(0x1000), A) shouldBe 0x72C71000
        compile(LD, ArgIndirectX(0x10), A) shouldBe 0x92D710
        compile(LD, ArgIndirectX(0x1000), A) shouldBe 0x72D71000
        compile(LD, ArgIndirectY(0x10), A) shouldBe 0x91D710

        // half register exchanges
        compile(LD, A, XL) shouldBe 0x9F
        compile(LD, XL, A) shouldBe 0x97
        compile(LD, A, YL) shouldBe 0x909F
        compile(LD, YL, A) shouldBe 0x9097
        compile(LD, A, XH) shouldBe 0x9E
        compile(LD, XH, A) shouldBe 0x95
        compile(LD, A, YH) shouldBe 0x909E
        compile(LD, YH, A) shouldBe 0x9095
    }

    @Test fun `addw and subw sp and indexed forms`() {
        compile(ADDW, SP, 0x9.toImm()) shouldBe 0x5B09
        compile(SUBW, SP, 0x9.toImm()) shouldBe 0x5209
        compile(ADDW, X, ArgOffSp(0x10)) shouldBe 0x72FB10
        compile(SUBW, X, ArgOffSp(0x10)) shouldBe 0x72F010
        compile(ADDW, Y, ArgOffSp(0x10)) shouldBe 0x72F910
        compile(SUBW, Y, ArgOffSp(0x10)) shouldBe 0x72F210
    }

    @Test fun `resolved label argument`() {
        val resolver = { _: Int, labelOffset: Int -> labelOffset }
        val label = ArgLabel("loop", "loop", SourceLocation("test", 1, 1), resolver, resolved = 0x1234)
        compile(JP, label) shouldBe 0xCC1234

        val relResolver = { currentOffset: Int, labelOffset: Int -> (labelOffset - currentOffset) - 2 }
        val relLabel = ArgLabel("loop", "loop", SourceLocation("test", 2, 1), relResolver, resolved = -3)
        compile(JRA, relLabel) shouldBe 0x20FD
    }

    @Test fun `immediate out of range`() {
        shouldThrow<AsmCompileException> {
            compile(ADD, A, 256.toImm())
        }.message shouldBe "Operand out of range (-128 <= s <= 255): 256"

        shouldThrow<AsmCompileException> {
            compile(LDW, X, 65536.toImm())
        }.message shouldBe "Operand out of range (-32768 <= s <= 65535): 65536"

        shouldThrow<AsmCompileException> {
            compile(BRES, 0x1000.toArg(), 8.toImm())
        }.message shouldBe "Operand out of range (0 <= s <= 7): 8"
    }

    @Test fun `address out of range`() {
        shouldThrow<AsmCompileException> {
            compile(JP, 0x10000.toArg())
        }.message shouldBe "Operand out of range (-32768 <= s <= 65535): 65536"

        shouldThrow<AsmCompileException> {
            compile(CALLF, 0x1000000.toArg())
        }.message shouldBe "Operand out of range (-8388608 <= s <= 16777215): 16777216"
    }

    @Test fun `relative offset out of range`() {
        shouldThrow<AsmCompileException> {
            compile(JRA, 128.toArg())
        }.message shouldBe "Operand out of range (-128 <= s <= 127): 128"

        shouldThrow<AsmCompileException> {
            compile(CALLR, (-129).toArg())
        }.message shouldBe "Operand out of range (-128 <= s <= 127): -129"
    }

    @Test fun `wrong arguments`() {
        shouldThrow<AsmCompileException> {
            compile(NOP, 0x01.toArg())
        }.message shouldBe "Garbage after instruction: 1"

        shouldThrow<AsmCompileException> {
            compile(PUSH)
        }.message shouldBe "Argument expected"

        shouldThrow<AsmCompileException> {
            compile(ADD, X, 0x12.toImm())
        }.message shouldBe "A expected: x"

        shouldThrow<AsmCompileException> {
            compile(MUL, A, A)
        }.message shouldBe "X or Y expected: a"

        shouldThrow<AsmCompileException> {
            compile(DIVW, X, X)
        }.message shouldBe "Y expected: x"

        shouldThrow<AsmCompileException> {
            compile(JP, A)
        }.message shouldBe "Wrong source operand: a"

        shouldThrow<AsmCompileException> {
            compile(CLRW, A)
        }.message shouldBe "X or Y expected: a"

        shouldThrow<AsmCompileException> {
            compile(LD, X, Y)
        }.message shouldBe "A expected: x"

        shouldThrow<AsmCompileException> {
            compile(BTJT, 0x1000.toArg(), 1.toImm(), A)
        }.message shouldBe "Number expected: a"

        shouldThrow<AsmCompileException> {
            compile(MOV, A, 0x10.toArg())
        }.message shouldBe "Address expected: a"
    }

    @Test fun predicates() {
        isStm8Instruction("mov") shouldBe true
        isStm8Instruction("BTJT") shouldBe true
        isStm8Instruction("sbb") shouldBe false

        isStm8Register("a") shouldBe true
        isStm8Register("XL") shouldBe true
        isStm8Register("SP") shouldBe true
        isStm8Register("B") shouldBe false
    }

    @Test fun `str and getByName`() {
        NOP.str() shouldBe "nop"
        ADD.str(A, 0x12.toImm()) shouldBe "add\ta, #18"
        LDW.str(X, 0x50.toArg()) shouldBe "ldw\tx, 80"
        MOV.str(0x8000.toArg(), 0xaa.toImm()) shouldBe "mov\t32768, #170"

        STM8Cmd.getByName("mov") shouldBe MOV
        STM8Cmd.getByName("Btjt") shouldBe BTJT
        STM8Cmd.getByName("nonexistent") shouldBe null
    }

    private fun compile(cmd: STM8Cmd, vararg args: AsmArg): Long {
        val sz = cmd.size(*args)
        val out = BinaryOutput(Endian.LITTLE).apply {
            gotoAddress(0)
            reserve(sz)
            allocatePages()
            gotoAddress(0)
        }
        cmd.compile(out, *args)
        val page = out.pages[0]
        sz shouldBeGreaterThan 0
        sz shouldBeLessThanOrEqual 8
        var result = 0L
        for (i in 0 until sz) {
            result = (result shl 8) or page[i].toLong()
        }
        return result
    }

    private fun Int.toArg(): ArgNumber = ArgNumber(this)
    private fun Int.toImm(): ArgImm = ArgImm(this)
}
