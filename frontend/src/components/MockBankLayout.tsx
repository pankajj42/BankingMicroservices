import { AppBar, Box, Button, Container, Stack, Toolbar, Typography } from "@mui/material";
import { Link as RouterLink, Outlet } from "react-router-dom";

export function MockBankLayout() {
  return (
    <Box>
      <AppBar position="sticky" color="secondary">
        <Toolbar className="flex justify-between gap-4">
          <Typography variant="h6">Mock External Bank</Typography>
          <Stack direction="row" spacing={1}>
            <Button color="inherit" component={RouterLink} to="/mock-bank/transfer/initiate">
              Outgoing Transfer
            </Button>
            <Button color="inherit" component={RouterLink} to="/mock-bank/transfer/incoming">
              Incoming Transfer
            </Button>
            <Button color="inherit" component={RouterLink} to="/app/login">
              Go to Banking App
            </Button>
          </Stack>
        </Toolbar>
      </AppBar>
      <Container maxWidth="md" sx={{ py: 4 }}>
        <Outlet />
      </Container>
    </Box>
  );
}

