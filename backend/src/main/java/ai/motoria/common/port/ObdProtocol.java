package ai.motoria.common.port;

/**
 * On-board diagnostics generation of a vehicle (add-lectura-obd, design D1). OBD_II includes EOBD and JOBD: codes of
 * five characters (P0301). OBD_I codes belong to each make, usually numeric of two or three digits ("12", "Code 34").
 */
public enum ObdProtocol {
    OBD_I,
    OBD_II
}
