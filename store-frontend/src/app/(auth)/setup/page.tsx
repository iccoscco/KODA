import { notFound } from "next/navigation";
import SetupWizard from "@/features/edge/components/SetupWizard";
import { IS_EDGE } from "@/shared/config/edge";

export default function SetupPage() {
    // Solo existe en la app instalada.
    if (!IS_EDGE) notFound();
    return <SetupWizard />;
}
