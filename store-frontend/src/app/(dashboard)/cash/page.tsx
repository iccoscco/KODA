import Cash from "@/features/cash";
import SedeRequired from "@/features/sedes/components/SedeRequired";

export default function CashPage() {
    return (
        <SedeRequired action="abrir caja, crear cajas y registrar ventas">
            <Cash />
        </SedeRequired>
    );
}
